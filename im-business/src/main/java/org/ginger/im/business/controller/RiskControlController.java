package org.ginger.im.business.controller;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.risk.annotation.RiskField;
import org.ginger.im.risk.dto.RuleEvalResult;
import org.ginger.im.risk.engine.GroovyEngineManager;
import org.ginger.im.risk.engine.SemanticNlpAuditClient;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * 工业级动态风控与 NLP 语义审计 REST API 控制器 (im-business & im-admin-backend 统一配置入口)
 *
 * @author ginger
 */
@Slf4j
@RestController
@RequestMapping("/api/business/risk")
public class RiskControlController {

    public static class MessageAuditRequest {
        @RiskField
        private String content;

        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
    }

    /**
     * 1. 实时长文本拼音/拆字/NLP 语义前置风控审计
     */
    @PostMapping("/audit-text")
    public Map<String, Object> auditText(@RequestParam("text") String text) {
        Map<String, Object> response = new HashMap<>();

        // 1. 本地拼音/拆字归一化 NLP 校验
        boolean isSafe = SemanticNlpAuditClient.getInstance().isSafeText(text);
        if (!isSafe) {
            response.put("passed", false);
            response.put("reason", "消息包含谐音、拆字或违规敏感语义，已被风控拦截");
            return response;
        }

        // 2. 穿透 Groovy 动态风控沙箱规则链
        MessageAuditRequest req = new MessageAuditRequest();
        req.setContent(text);
        RuleEvalResult result = GroovyEngineManager.getInstance().evaluatePipeline(req);

        response.put("passed", result.isPassed());
        response.put("reason", result.getReason());
        response.put("executionTimeMs", result.getExecutionTimeMs());
        return response;
    }

    /**
     * 2. 后端控制台在线热更新 Groovy 动态风控规则脚本 (无需重启服务器)
     */
    @PostMapping("/update-groovy-rule")
    public Map<String, Object> updateGroovyRule(
            @RequestParam("ruleKey") String ruleKey,
            @RequestParam("scriptSrc") String scriptSrc,
            @RequestParam(value = "ruleName", defaultValue = "自定义风控规则") String ruleName,
            @RequestParam(value = "actionType", defaultValue = "REJECT") String actionType,
            @RequestParam(value = "priority", defaultValue = "1") int priority) {

        Map<String, Object> response = new HashMap<>();
        boolean success = GroovyEngineManager.getInstance().reloadRule(ruleKey, scriptSrc, ruleName, actionType, priority);
        response.put("success", success);
        response.put("ruleKey", ruleKey);
        response.put("message", success ? "Groovy 风控规则热重载成功" : "Groovy 脚本编译失败，已拒绝卸载原规则");
        return response;
    }

    /**
     * 3. 在线配置 NLP 语义分类 API 节点与灵敏度门槛
     */
    @PostMapping("/update-nlp-config")
    public Map<String, Object> updateNlpConfig(
            @RequestParam("apiUrl") String apiUrl,
            @RequestParam("apiKey") String apiKey,
            @RequestParam(value = "threshold", defaultValue = "0.85") double threshold) {

        Map<String, Object> response = new HashMap<>();
        SemanticNlpAuditClient.getInstance().setConfig(apiUrl, apiKey, threshold);
        response.put("success", true);
        response.put("apiUrl", apiUrl);
        response.put("threshold", threshold);
        response.put("message", "NLP 语义风控配置成功更新");
        return response;
    }
}
