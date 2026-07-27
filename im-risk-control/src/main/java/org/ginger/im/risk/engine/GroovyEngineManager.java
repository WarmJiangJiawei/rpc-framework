package org.ginger.im.risk.engine;

import groovy.lang.GroovyClassLoader;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.risk.annotation.RiskField;

import java.lang.reflect.Field;
import java.security.MessageDigest;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 基于 Groovy 的动态风控校验规则引擎
 * 拥有完全防护 Metaspace ClassLoader 泄漏的热重载机制
 *
 * @author ginger
 */
@Slf4j
public class GroovyEngineManager {

    private static final GroovyEngineManager INSTANCE = new GroovyEngineManager();
    // 脚本 MD5 增量缓存：防止相同代码被重复编译产生冗余 Class 导致 Metaspace OOM
    private final Map<String, String> scriptMd5Map = new ConcurrentHashMap<>();
    // 规则键与编译类的映射
    private final Map<String, Object> compiledRules = new ConcurrentHashMap<>();

    private GroovyEngineManager() {}

    public static GroovyEngineManager getInstance() {
        return INSTANCE;
    }

    /**
     * 自动提取注解字段并执行风控过滤
     */
    public boolean evaluateFields(Object messageObj, String ruleKey) {
        if (messageObj == null) return true;
        
        Class<?> clazz = messageObj.getClass();
        for (Field field : clazz.getDeclaredFields()) {
            if (field.isAnnotationPresent(RiskField.class)) {
                field.setAccessible(true);
                try {
                    String value = (String) field.get(messageObj);
                    // 获取规则引擎实例执行动态匹配
                    Object engine = compiledRules.get(ruleKey);
                    if (engine != null) {
                        // 动态反射调用 evaluate 方法
                        java.lang.reflect.Method evaluateMethod = engine.getClass()
                                .getMethod("evaluate", String.class);
                        boolean passed = (boolean) evaluateMethod.invoke(engine, value);
                        if (!passed) {
                            log.warn("Field [{}] content was blocked by Groovy rule [{}]", field.getName(), ruleKey);
                            return false;
                        }
                    }
                } catch (Exception e) {
                    log.error("Automatic Field Extraction and audit failed", e);
                }
            }
        }
        return true;
    }

    /**
     * 热重载 Groovy 脚本内容：采用全新 GroovyClassLoader 隔离防 Metaspace 溢出
     */
    public synchronized boolean reloadRule(String ruleKey, String scriptSrc) {
        if (ruleKey == null || scriptSrc == null) return false;
        
        try {
            // 1. 进行 MD5 增量比对，内容无变化则不做重复编译
            String currentMd5 = calculateMd5(scriptSrc);
            if (currentMd5.equals(scriptMd5Map.get(ruleKey))) {
                log.info("Rule [{}] code unchanged. Bypassing compilation.", ruleKey);
                return true;
            }

            // 2. 隔离编译：为防止旧的 Class 与 ClassLoader 驻留在 JVM 造成 Metaspace 泄漏，
            // 必须新建 ClassLoader。老 ClassLoader 失去强引用后会在下一次垃圾回收时被自动整体销毁。
            try (GroovyClassLoader gcl = new GroovyClassLoader(this.getClass().getClassLoader())) {
                Class<?> groovyClass = gcl.parseClass(scriptSrc);
                Object newInstance = groovyClass.getDeclaredConstructor().newInstance();
                
                compiledRules.put(ruleKey, newInstance);
                scriptMd5Map.put(ruleKey, currentMd5);
                log.info("Successfully hot-reloaded Groovy rule [{}], dynamic rules updated.", ruleKey);
                return true;
            }
        } catch (Exception e) {
            log.error("Failed to compile or reload Groovy rule for key: {}", ruleKey, e);
            return false;
        }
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
