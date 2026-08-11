package org.ginger.im.admin.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import groovy.lang.GroovyClassLoader;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.risk.engine.GroovyEngineManager;
import org.ginger.im.storage.entity.GroovyRuleEntity;
import org.ginger.im.storage.entity.GroovyRuleVersionEntity;
import org.ginger.im.storage.repository.GroovyRuleRepository;
import org.ginger.im.storage.repository.GroovyRuleVersionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Slf4j
@RestController
@RequestMapping("/api/admin/rules")
@CrossOrigin(origins = "*")
public class RuleManagementController {

    @Autowired
    private GroovyRuleRepository groovyRuleRepository;

    @Autowired
    private GroovyRuleVersionRepository groovyRuleVersionRepository;

    @Autowired(required = false)
    private StringRedisTemplate stringRedisTemplate;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 1. 查询所有 Groovy 风控规则策略管线列表 (100% JPA)
     */
    @GetMapping("/list")
    public Map<String, Object> getRuleList() {
        Map<String, Object> response = new HashMap<>();
        try {
            List<GroovyRuleEntity> list = groovyRuleRepository.findAll();
            list.sort(Comparator.comparingInt(r -> r.getPriority() != null ? r.getPriority() : 99));

            response.put("success", true);
            response.put("rules", list);
            return response;
        } catch (Exception e) {
            log.error("查询风控规则列表失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "查询规则列表失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 2. 实时保存、新建规则并全网关发布【Groovy 热更新上线】(100% JPA + Redis Pub/Sub)
     */
    @PostMapping("/save-and-reload")
    public Map<String, Object> saveAndReloadRule(@RequestBody Map<String, String> payload) {
        Map<String, Object> response = new HashMap<>();
        try {
            String ruleKey = payload.get("ruleKey");
            String ruleName = payload.get("ruleName");
            String description = payload.get("description");
            String scriptContent = payload.get("scriptContent");
            String actionType = payload.getOrDefault("actionType", "REJECT");
            String changeLog = payload.getOrDefault("changeLog", "控制台规则更新");
            Integer priority = payload.containsKey("priority") ? Integer.parseInt(payload.get("priority")) : 1;

            if (ruleKey == null || ruleKey.trim().isEmpty() || scriptContent == null || scriptContent.trim().isEmpty()) {
                response.put("success", false);
                response.put("message", "规则 Key 与 Groovy 脚本内容不能为空");
                return response;
            }

            String cleanKey = ruleKey.trim();
            String cleanScript = scriptContent.trim();

            // 1. 本地动态编译测试与热重载 (带 SecureASTCustomizer 沙箱)
            boolean reloadOk = GroovyEngineManager.getInstance().reloadRule(cleanKey, cleanScript, ruleName, actionType, priority);
            if (!reloadOk) {
                response.put("success", false);
                response.put("message", "Groovy 脚本编译失败，请检查语法结构！");
                return response;
            }

            // 2. 落盘 MySQL 主数据库 (100% 纯 JPA)
            Optional<GroovyRuleEntity> existingOpt = groovyRuleRepository.findByRuleKey(cleanKey);
            GroovyRuleEntity rule;
            String newVersion = "v1.0.0";

            if (existingOpt.isPresent()) {
                rule = existingOpt.get();
                if (ruleName != null) rule.setRuleName(ruleName);
                if (description != null) rule.setDescription(description);
                rule.setScriptContent(cleanScript);
                rule.setActionType(actionType);
                rule.setPriority(priority);
                rule.setStatus(1);

                try {
                    String oldVer = rule.getVersion() != null ? rule.getVersion() : "v1.0.0";
                    String sub = oldVer.replace("v", "");
                    String[] parts = sub.split("\\.");
                    int patch = Integer.parseInt(parts[parts.length - 1]) + 1;
                    newVersion = "v" + parts[0] + "." + parts[1] + "." + patch;
                } catch (Exception e) {
                    newVersion = "v1.0." + System.currentTimeMillis() % 100;
                }
                rule.setVersion(newVersion);

            } else {
                rule = GroovyRuleEntity.builder()
                        .ruleKey(cleanKey)
                        .ruleName(ruleName != null ? ruleName : cleanKey)
                        .description(description != null ? description : "自定义动态风控策略")
                        .scriptContent(cleanScript)
                        .version(newVersion)
                        .actionType(actionType)
                        .priority(priority)
                        .hitCount(0L)
                        .status(1)
                        .build();
            }
            groovyRuleRepository.save(rule);

            // 3. 记录历史版本快照表 (支持版本回滚与审计)
            GroovyRuleVersionEntity versionEntity = GroovyRuleVersionEntity.builder()
                    .ruleKey(cleanKey)
                    .version(newVersion)
                    .operator("admin")
                    .scriptContent(cleanScript)
                    .changeLog(changeLog)
                    .build();
            groovyRuleVersionRepository.save(versionEntity);

            // 4. 广播 Redis Pub/Sub 频道 im:groovy:reload 让所有网关节点同步热更新
            if (stringRedisTemplate != null) {
                try {
                    Map<String, String> pubMsg = new HashMap<>();
                    pubMsg.put("ruleKey", cleanKey);
                    pubMsg.put("scriptContent", cleanScript);
                    pubMsg.put("actionType", actionType);
                    stringRedisTemplate.convertAndSend("im:groovy:reload", MAPPER.writeValueAsString(pubMsg));
                    log.info("[GroovyHotReload] 已向 Redis 频道 im:groovy:reload 广播热更新指令: {}", cleanKey);
                } catch (Exception ex) {
                    log.warn("Redis 广播 Groovy 热更新提醒降级: {}", ex.getMessage());
                }
            }

            log.info("管理员成功热更新发布 Groovy 风控规则 [{}] 版本: {}", cleanKey, newVersion);

            response.put("success", true);
            response.put("version", newVersion);
            response.put("message", "Groovy 风控策略 [" + cleanKey + "] 热更新发布成功！版本 [" + newVersion + "] 已全网关即时生效。");
            return response;

        } catch (Exception e) {
            log.error("保存并热重载 Groovy 规则失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "热更新失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 3. 查询特定规则的版本变更历史记录 (支持审计与对比)
     */
    @GetMapping("/versions")
    public Map<String, Object> getRuleVersions(@RequestParam("ruleKey") String ruleKey) {
        Map<String, Object> response = new HashMap<>();
        try {
            List<GroovyRuleVersionEntity> versions = groovyRuleVersionRepository.findByRuleKeyOrderByIdDesc(ruleKey.trim());
            response.put("success", true);
            response.put("versions", versions);
            return response;
        } catch (Exception e) {
            log.error("获取规则版本历史失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "获取版本历史失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 4. 一键回滚规则到特定历史版本 (Rollback to Snapshot)
     */
    @PostMapping("/rollback")
    public Map<String, Object> rollbackRuleVersion(@RequestParam("versionId") Long versionId) {
        Map<String, Object> response = new HashMap<>();
        try {
            Optional<GroovyRuleVersionEntity> vOpt = groovyRuleVersionRepository.findById(versionId);
            if (vOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "指定的历史版本快照不存在");
                return response;
            }

            GroovyRuleVersionEntity snapshot = vOpt.get();
            String ruleKey = snapshot.getRuleKey();
            String scriptContent = snapshot.getScriptContent();

            // 1. 热编译验证
            boolean reloadOk = GroovyEngineManager.getInstance().reloadRule(ruleKey, scriptContent);
            if (!reloadOk) {
                response.put("success", false);
                response.put("message", "回滚版本的脚本编译失败");
                return response;
            }

            // 2. 更新主表记录
            Optional<GroovyRuleEntity> mainOpt = groovyRuleRepository.findByRuleKey(ruleKey);
            if (mainOpt.isPresent()) {
                GroovyRuleEntity mainRule = mainOpt.get();
                mainRule.setScriptContent(scriptContent);
                mainRule.setVersion(snapshot.getVersion() + "-rollback");
                groovyRuleRepository.save(mainRule);
            }

            // 3. 广播 Redis 同步
            if (stringRedisTemplate != null) {
                try {
                    Map<String, String> pubMsg = new HashMap<>();
                    pubMsg.put("ruleKey", ruleKey);
                    pubMsg.put("scriptContent", scriptContent);
                    stringRedisTemplate.convertAndSend("im:groovy:reload", MAPPER.writeValueAsString(pubMsg));
                } catch (Exception ex) {}
            }

            log.info("管理员成功将风控规则 [{}] 回滚到版本: {}", ruleKey, snapshot.getVersion());

            response.put("success", true);
            response.put("message", "已成功将规则 [" + ruleKey + "] 回滚到历史版本 [" + snapshot.getVersion() + "]！");
            return response;

        } catch (Exception e) {
            log.error("回滚版本失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "回滚失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 5. 规则启用 / 停用状态切换 (生效即激活，停用即卸载)
     */
    @PostMapping("/status")
    public Map<String, Object> toggleRuleStatus(
            @RequestParam("ruleKey") String ruleKey,
            @RequestParam("status") Integer status) {
        Map<String, Object> response = new HashMap<>();
        try {
            Optional<GroovyRuleEntity> rOpt = groovyRuleRepository.findByRuleKey(ruleKey.trim());
            if (rOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "规则不存在");
                return response;
            }

            GroovyRuleEntity rule = rOpt.get();
            rule.setStatus(status);
            groovyRuleRepository.save(rule);

            // 规则停用 (0) 时从网关内存中物理卸载；开启 (1) 时进行热加载
            if (status == 0) {
                GroovyEngineManager.getInstance().removeRule(ruleKey);
            } else {
                GroovyEngineManager.getInstance().reloadRule(ruleKey, rule.getScriptContent());
            }

            // 广播全网关节点同步停用/激活
            if (stringRedisTemplate != null) {
                try {
                    Map<String, String> pubMsg = new HashMap<>();
                    pubMsg.put("ruleKey", ruleKey);
                    if (status == 0) {
                        pubMsg.put("action", "remove");
                    } else {
                        pubMsg.put("scriptContent", rule.getScriptContent());
                    }
                    stringRedisTemplate.convertAndSend("im:groovy:reload", MAPPER.writeValueAsString(pubMsg));
                } catch (Exception ex) {}
            }

            log.info("管理员将 Groovy 风控规则 [{}] 状态更新为: {}", ruleKey, status);

            response.put("success", true);
            response.put("message", status == 1 ? "规则 [" + ruleKey + "] 已激活上线生效" : "规则 [" + ruleKey + "] 已关断下线停用");
            return response;

        } catch (Exception e) {
            log.error("切换规则状态失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "状态切换失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 6. 删除自定义风控规则
     */
    @PostMapping("/delete")
    @Transactional
    public Map<String, Object> deleteRule(@RequestParam("ruleKey") String ruleKey) {
        Map<String, Object> response = new HashMap<>();
        try {
            String cleanKey = ruleKey.trim();
            Optional<GroovyRuleEntity> rOpt = groovyRuleRepository.findByRuleKey(cleanKey);
            if (rOpt.isPresent()) {
                groovyRuleRepository.delete(rOpt.get());
                GroovyEngineManager.getInstance().removeRule(cleanKey);

                // 广播 Redis 频道通知网关卸载
                if (stringRedisTemplate != null) {
                    try {
                        Map<String, String> pubMsg = new HashMap<>();
                        pubMsg.put("ruleKey", cleanKey);
                        pubMsg.put("action", "remove");
                        stringRedisTemplate.convertAndSend("im:groovy:reload", MAPPER.writeValueAsString(pubMsg));
                    } catch (Exception ex) {}
                }

                log.info("管理员成功删除风控规则 [{}]", cleanKey);
                response.put("success", true);
                response.put("message", "自定义规则 [" + cleanKey + "] 已成功删除并从网关卸载！");
                return response;
            } else {
                response.put("success", false);
                response.put("message", "规则不存在");
                return response;
            }
        } catch (Exception e) {
            log.error("删除风控规则失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "删除规则失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 7. 在线模拟测试沙箱 (不影响生产规则)
     */
    @PostMapping("/test-eval")
    public Map<String, Object> testEval(@RequestBody Map<String, String> payload) {
        Map<String, Object> response = new HashMap<>();
        long start = System.currentTimeMillis();
        try {
            String scriptContent = payload.get("scriptContent");
            String sampleText = payload.get("sampleText");

            if (scriptContent == null || scriptContent.trim().isEmpty()) {
                response.put("success", false);
                response.put("message", "脚本内容不能为空");
                return response;
            }

            try (GroovyClassLoader gcl = new GroovyClassLoader(this.getClass().getClassLoader())) {
                Class<?> groovyClass = gcl.parseClass(scriptContent.trim());
                Object instance = groovyClass.getDeclaredConstructor().newInstance();
                java.lang.reflect.Method method = groovyClass.getMethod("evaluate", String.class);

                boolean passed = (boolean) method.invoke(instance, sampleText != null ? sampleText : "");
                long cost = System.currentTimeMillis() - start;

                response.put("success", true);
                response.put("passed", passed);
                response.put("costMs", cost);
                response.put("resultText", passed ? "[PASS] 审计通过，未触发敏感规则。" : "[FAIL] 触发风控拦截！已被 Groovy 规则关断。");
                return response;
            }
        } catch (Exception e) {
            long cost = System.currentTimeMillis() - start;
            response.put("success", false);
            response.put("passed", false);
            response.put("costMs", cost);
            response.put("message", "语法编译或执行异常: " + e.getMessage());
            return response;
        }
    }
}
