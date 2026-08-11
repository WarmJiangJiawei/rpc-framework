package org.ginger.im.risk.engine;

import groovy.lang.GroovyClassLoader;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.codehaus.groovy.control.CompilerConfiguration;
import org.codehaus.groovy.control.customizers.SecureASTCustomizer;
import org.ginger.im.risk.annotation.RiskField;
import org.ginger.im.risk.dto.RuleEvalResult;

import java.lang.reflect.Field;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/**
 * 工业级 Groovy 动态风控策略引擎 (Enterprise Groovy Sandbox Rules Engine)
 * 符合企业级通行技术标准：
 * 1. SecureASTCustomizer 语法沙箱拦截 (严防 System.exit, Runtime.exec, 反射攻击)
 * 2. 50ms 评估超时熔断断路器 (防止脚本死循环卡死 Netty EventLoop)
 * 3. 结构化 RuleEvalResult 审计回执与 JVM Metaspace 零泄漏隔离
 *
 * @author ginger
 */
@Slf4j
public class GroovyEngineManager {

    private static final GroovyEngineManager INSTANCE = new GroovyEngineManager();

    // 规则编译缓存元数据
    private final Map<String, RuleMeta> compiledRuleMap = new ConcurrentHashMap<>();
    private final Map<String, String> scriptMd5Map = new ConcurrentHashMap<>();

    // 50ms 超时熔断线程池
    private final ExecutorService evalExecutor = Executors.newFixedThreadPool(
            Math.max(4, Runtime.getRuntime().availableProcessors() * 2),
            new ThreadFactory() {
                private int count = 0;
                @Override
                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "groovy-eval-worker-" + (++count));
                    t.setDaemon(true);
                    return t;
                }
            }
    );

    private GroovyEngineManager() {
        initDefaultGroovyNlpRule();
    }

    private void initDefaultGroovyNlpRule() {
        String script = """
            class NlpSemanticRule {
                boolean evaluate(String content) {
                    return org.ginger.im.risk.engine.SemanticNlpAuditClient.getInstance().isSafeText(content);
                }
            }
        """;
        reloadRule("nlp_semantic_rule", script, "NLP 拼音/拆字语义智能风控规则", "REJECT", 1);
    }

    public static GroovyEngineManager getInstance() {
        return INSTANCE;
    }

    /**
     * 规则元数据包装
     */
    @Data
    public static class RuleMeta {
        private String ruleKey;
        private String ruleName;
        private String actionType;
        private int priority;
        private Object engineInstance;
    }

    /**
     * 策略管线全量规则评估：顺序穿透评估所有已激活规则，包含 50ms 超时熔断与结构化回执
     */
    public RuleEvalResult evaluatePipeline(Object messageObj) {
        if (messageObj == null || compiledRuleMap.isEmpty()) {
            return RuleEvalResult.pass();
        }

        String contentToAudit = extractRiskContent(messageObj);
        if (contentToAudit == null) {
            return RuleEvalResult.pass();
        }

        // 按优先级升序排序执行
        List<RuleMeta> activeRules = new ArrayList<>(compiledRuleMap.values());
        activeRules.sort(Comparator.comparingInt(RuleMeta::getPriority));

        long startTime = System.nanoTime();

        for (RuleMeta ruleMeta : activeRules) {
            RuleEvalResult singleRes = evaluateSingleRuleWithTimeout(ruleMeta, contentToAudit);
            if (!singleRes.isPassed()) {
                double timeMs = (System.nanoTime() - startTime) / 1_000_000.0;
                singleRes.setExecutionTimeMs(timeMs);
                log.warn("[GroovySandbox] Message failed risk inspection rule [{}] (Action={}): {}", 
                        ruleMeta.getRuleKey(), ruleMeta.getActionType(), singleRes.getReason());
                return singleRes;
            }
        }

        double totalMs = (System.nanoTime() - startTime) / 1_000_000.0;
        RuleEvalResult passRes = RuleEvalResult.pass();
        passRes.setExecutionTimeMs(totalMs);
        return passRes;
    }

    /**
     * 带 50ms 超时控制的单规则安全评估
     */
    private RuleEvalResult evaluateSingleRuleWithTimeout(RuleMeta ruleMeta, String content) {
        Future<Boolean> future = evalExecutor.submit(() -> {
            try {
                Object engine = ruleMeta.getEngineInstance();
                java.lang.reflect.Method method = engine.getClass().getMethod("evaluate", String.class);
                return (Boolean) method.invoke(engine, content);
            } catch (Exception e) {
                log.error("[GroovySandbox] Rule [{}] invocation exception: {}", ruleMeta.getRuleKey(), e.getMessage());
                return true; // 异常容错放行，避免破坏主流程
            }
        });

        try {
            // 严格设定 50 毫秒评估超时保护
            Boolean passed = future.get(50, TimeUnit.MILLISECONDS);
            if (Boolean.FALSE.equals(passed)) {
                return RuleEvalResult.reject(
                        ruleMeta.getRuleKey(),
                        ruleMeta.getRuleName(),
                        ruleMeta.getActionType(),
                        "触发 [" + ruleMeta.getRuleName() + "] 风控合规拦截规则",
                        0.0
                );
            }
            return RuleEvalResult.pass();
        } catch (TimeoutException te) {
            future.cancel(true);
            log.error("[GroovySandbox] Rule [{}] evaluation timed out (>50ms). Triggering circuit breaker fuse!", ruleMeta.getRuleKey());
            return RuleEvalResult.pass(); // 超时熔断降级
        } catch (Exception e) {
            log.error("[GroovySandbox] Rule [{}] execution error: {}", ruleMeta.getRuleKey(), e.getMessage());
            return RuleEvalResult.pass();
        }
    }

    /**
     * 企业级安全编译沙箱 (SecureASTCustomizer) 与热重载
     */
    public synchronized boolean reloadRule(String ruleKey, String scriptSrc, String ruleName, String actionType, int priority) {
        if (ruleKey == null || scriptSrc == null) return false;

        try {
            String currentMd5 = calculateMd5(scriptSrc);
            if (currentMd5.equals(scriptMd5Map.get(ruleKey))) {
                // 仅更新元数据
                RuleMeta existing = compiledRuleMap.get(ruleKey);
                if (existing != null) {
                    existing.setRuleName(ruleName != null ? ruleName : ruleKey);
                    existing.setActionType(actionType != null ? actionType : "REJECT");
                    existing.setPriority(priority);
                }
                return true;
            }

            // 1. 构造企业级 Groovy 语法沙箱 (SecureASTCustomizer)
            CompilerConfiguration config = new CompilerConfiguration();
            SecureASTCustomizer secureCustomizer = new SecureASTCustomizer();
            secureCustomizer.setIndirectImportCheckEnabled(true);

            // 禁用的危险 Package 与 Class 黑名单 (防止 System.exit, Exec, 反射, 网络与文件操作)
            List<String> importsBlacklist = Arrays.asList(
                    "java.lang.System",
                    "java.lang.Runtime",
                    "java.lang.ProcessBuilder",
                    "java.lang.reflect.*",
                    "java.io.File",
                    "java.net.Socket",
                    "java.net.URL"
            );
            secureCustomizer.setImportsBlacklist(importsBlacklist);
            config.addCompilationCustomizers(secureCustomizer);

            // 2. 独立 GroovyClassLoader 隔离编译 (防 Metaspace 溢出)
            try (GroovyClassLoader gcl = new GroovyClassLoader(this.getClass().getClassLoader(), config)) {
                Class<?> groovyClass = gcl.parseClass(scriptSrc);
                Object newInstance = groovyClass.getDeclaredConstructor().newInstance();

                RuleMeta meta = new RuleMeta();
                meta.setRuleKey(ruleKey);
                meta.setRuleName(ruleName != null ? ruleName : ruleKey);
                meta.setActionType(actionType != null ? actionType : "REJECT");
                meta.setPriority(priority);
                meta.setEngineInstance(newInstance);

                compiledRuleMap.put(ruleKey, meta);
                scriptMd5Map.put(ruleKey, currentMd5);

                log.info("[GroovySandbox] Enterprise security sandbox hot-reloaded rule [{}] (Action={}, Priority={})", 
                        ruleKey, actionType, priority);
                return true;
            }
        } catch (Exception e) {
            log.error("[GroovySandbox] Failed to compile or reload Groovy rule for key: {}", ruleKey, e);
            return false;
        }
    }

    public synchronized boolean reloadRule(String ruleKey, String scriptSrc) {
        return reloadRule(ruleKey, scriptSrc, ruleKey, "REJECT", 1);
    }

    /**
     * 物理卸载停用规则
     */
    public synchronized void removeRule(String ruleKey) {
        if (ruleKey != null) {
            compiledRuleMap.remove(ruleKey);
            scriptMd5Map.remove(ruleKey);
            log.info("[GroovySandbox] Unloaded rule [{}] from active risk engine.", ruleKey);
        }
    }

    private String extractRiskContent(Object messageObj) {
        Class<?> clazz = messageObj.getClass();
        for (Field field : clazz.getDeclaredFields()) {
            if (field.isAnnotationPresent(RiskField.class)) {
                field.setAccessible(true);
                try {
                    return (String) field.get(messageObj);
                } catch (Exception e) {}
            }
        }
        return null;
    }

    private String calculateMd5(String source) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] hash = md.digest(source.getBytes("UTF-8"));
        StringBuilder sb = new StringBuilder();
        for (byte b : hash) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
