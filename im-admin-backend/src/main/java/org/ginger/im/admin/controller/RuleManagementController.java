package org.ginger.im.admin.controller;

import org.ginger.im.risk.engine.GroovyEngineManager;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * 规则监控管理接口：供运维或安全主管动态热下发规则脚本
 *
 * @author ginger
 */
@RestController
@RequestMapping("/api/admin/rules")
public class RuleManagementController {

    /**
     * 热下发敏感词与风控规则代码
     */
    @PostMapping("/reload")
    public Map<String, Object> reloadRule(@RequestBody Map<String, String> payload) {
        Map<String, Object> response = new HashMap<>();
        String ruleKey = payload.get("ruleKey");
        String scriptContent = payload.get("scriptContent");

        if (ruleKey == null || scriptContent == null) {
            response.put("success", false);
            response.put("message", "RuleKey or scriptContent cannot be empty.");
            return response;
        }

        // 1. 调用 risk-control 引擎编译装载
        boolean success = GroovyEngineManager.getInstance().reloadRule(ruleKey, scriptContent);

        // 2. 广播更新事件（生产环境可通过 Redis Pub/Sub 或 ZooKeeper 监听热通知网关节点）
        
        response.put("success", success);
        response.put("message", success ? "Dynamic rule reloaded on gateway." : "Failed to load check logs.");
        return response;
    }
}
