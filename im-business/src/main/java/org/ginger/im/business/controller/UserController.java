package org.ginger.im.business.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * 信令控制与路由调度服务控制器
 * 提供用户鉴权、Token 派发、网关服务自动注册发现及负载均衡调度路由
 *
 * @author ginger
 */
@Slf4j
@RestController
@RequestMapping("/api/business")
public class UserController {

    @Autowired(required = false)
    private StringRedisTemplate stringRedisTemplate;

    private static final String GATEWAY_REDIS_SET = "im:gateways";
    private static final String TOKEN_PREFIX = "im:token:";

    /**
     * 用户登录并派发会话 Token 与接入网关地址（路由调度）
     */
    @PostMapping("/user/login")
    public Map<String, Object> login(@RequestParam String userId, @RequestParam String password) {
        Map<String, Object> response = new HashMap<>();

        // 1. 模拟校验用户名密码 (正常应查数据库)
        if (password == null || password.length() < 6) {
            response.put("success", false);
            response.put("message", "Invalid username or password.");
            return response;
        }

        // 2. 生成会话 Token 并存入 Redis，设 24 小时过期
        String token = UUID.randomUUID().toString().replace("-", "");
        if (stringRedisTemplate != null) {
            stringRedisTemplate.opsForValue().set(TOKEN_PREFIX + token, userId, 24, TimeUnit.HOURS);
        }

        // 3. 路由调度：从注册中心获取可用的 Netty 网关节点并进行简单负载均衡
        String targetGateway = selectGateway();

        response.put("success", true);
        response.put("userId", userId);
        response.put("token", token);
        response.put("gateway", targetGateway);
        log.info("User [{}] logged in. Dispatched token [{}] and gateway [{}]", userId, token, targetGateway);
        return response;
    }

    /**
     * 校验 Token 是否合法
     */
    @GetMapping("/user/verify-token")
    public String verifyToken(@RequestParam String token) {
        if (stringRedisTemplate == null || token == null) {
            // Redis 未连接时，测试环境下回退至允许任何 token，并返回 system 用户
            return "system";
        }
        
        String userId = stringRedisTemplate.opsForValue().get(TOKEN_PREFIX + token);
        if (userId != null) {
            log.info("Token [{}] verified successfully for user [{}]", token, userId);
            return userId;
        }
        
        log.warn("Invalid token verification request: [{}]", token);
        return "";
    }

    private static final String GATEWAY_KEY_PREFIX = "im:gateway:node:";

    /**
     * 网关服务节点动态注册上线（带 60s 租约 TTL 续约心跳）
     */
    @PostMapping("/gateway/register")
    public Map<String, Object> registerGateway(@RequestParam String ip, @RequestParam int port) {
        Map<String, Object> response = new HashMap<>();
        String address = ip + ":" + port;
        String key = GATEWAY_KEY_PREFIX + address;
        
        if (stringRedisTemplate != null) {
            stringRedisTemplate.opsForValue().set(key, String.valueOf(System.currentTimeMillis()), 60, TimeUnit.SECONDS);
            log.info("Gateway node lease renewed online: {} (TTL: 60s)", address);
        } else {
            log.info("Gateway node registered mock online (Redis offline): {}", address);
        }
        
        response.put("success", true);
        return response;
    }

    /**
     * 网关服务节点主动下线注销（立即剔除 Redis 租约）
     */
    @PostMapping("/gateway/unregister")
    public Map<String, Object> unregisterGateway(@RequestParam String ip, @RequestParam int port) {
        Map<String, Object> response = new HashMap<>();
        String address = ip + ":" + port;
        String key = GATEWAY_KEY_PREFIX + address;
        
        if (stringRedisTemplate != null) {
            stringRedisTemplate.delete(key);
            log.info("Gateway node lease deleted offline: {}", address);
        } else {
            log.info("Gateway node unregistered mock offline (Redis offline): {}", address);
        }
        
        response.put("success", true);
        return response;
    }

    /**
     * 路由调度算法：扫描 Redis 中带有活跃租约的网关，选择负载最优节点
     */
    private String selectGateway() {
        if (stringRedisTemplate == null) {
            return "127.0.0.1:8080"; // 默认回退本地单机节点
        }

        Set<String> keys = stringRedisTemplate.keys(GATEWAY_KEY_PREFIX + "*");
        if (keys == null || keys.isEmpty()) {
            return "127.0.0.1:8080"; // 默认单机节点
        }

        List<String> list = new ArrayList<>();
        for (String key : keys) {
            list.add(key.substring(GATEWAY_KEY_PREFIX.length()));
        }
        
        // 简易随机负载均衡选择器
        Collections.shuffle(list);
        return list.get(0);
    }
}
