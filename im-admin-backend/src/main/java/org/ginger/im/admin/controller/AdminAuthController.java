package org.ginger.im.admin.controller;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.storage.entity.AdminUserEntity;
import org.ginger.im.storage.repository.AdminUserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Slf4j
@RestController
@RequestMapping("/api/admin/auth")
@CrossOrigin(origins = "*")
public class AdminAuthController {

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // Token 简单内存 Session 存储 (生产可扩展 JWT)
    public static final Map<String, AdminUserEntity> TOKEN_SESSION_MAP = new HashMap<>();

    @Data
    public static class LoginRequest {
        private String username;
        private String password;
    }

    /**
     * 1. 管理员登录接口
     */
    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody LoginRequest req) {
        Map<String, Object> response = new HashMap<>();
        if (req == null || req.getUsername() == null || req.getPassword() == null) {
            response.put("success", false);
            response.put("message", "用户名或密码不能为空");
            return response;
        }

        String username = req.getUsername().trim();
        String password = req.getPassword().trim();

        Optional<AdminUserEntity> adminOpt = adminUserRepository.findByUsername(username);
        if (adminOpt.isEmpty()) {
            response.put("success", false);
            response.put("message", "管理员账号不存在");
            return response;
        }

        AdminUserEntity admin = adminOpt.get();
        if (admin.getStatus() != null && admin.getStatus() == 0) {
            response.put("success", false);
            response.put("message", "该管理员账号已被禁用");
            return response;
        }

        if (!admin.getPassword().equals(password)) {
            response.put("success", false);
            response.put("message", "密码错误");
            return response;
        }

        // 更新最后登录时间
        admin.setLastLoginTime(new Date());
        adminUserRepository.save(admin);

        // 生成唯一 Token 令牌
        String token = "admin_token_" + UUID.randomUUID().toString().replace("-", "");
        TOKEN_SESSION_MAP.put(token, admin);

        // 记录登录日志
        try {
            jdbcTemplate.update("""
                INSERT INTO admin_login_log (username, ip_address, status, message, created_time)
                VALUES (?, '127.0.0.1', 1, '登录成功', NOW())
            """, username);
        } catch (Exception ignored) {}

        log.info("[AdminAuth] 管理员 [{}] 登录成功，Token: {}", username, token);

        response.put("success", true);
        response.put("token", token);
        response.put("username", admin.getUsername());
        response.put("nickname", admin.getNickname());
        response.put("role", admin.getRole());
        response.put("message", "登录成功");
        return response;
    }

    /**
     * 2. 获取当前管理员信息
     */
    @GetMapping("/info")
    public Map<String, Object> getInfo(@RequestHeader(value = "Authorization", required = false) String token) {
        Map<String, Object> response = new HashMap<>();
        AdminUserEntity admin = getAdminByToken(token);
        if (admin == null) {
            response.put("success", false);
            response.put("message", "未登录或 Session 已过期");
            return response;
        }

        response.put("success", true);
        response.put("username", admin.getUsername());
        response.put("nickname", admin.getNickname());
        response.put("role", admin.getRole());
        response.put("lastLoginTime", admin.getLastLoginTime());
        return response;
    }

    /**
     * 3. 登出接口
     */
    @PostMapping("/logout")
    public Map<String, Object> logout(@RequestHeader(value = "Authorization", required = false) String token) {
        Map<String, Object> response = new HashMap<>();
        if (token != null) {
            String cleanToken = token.replace("Bearer ", "").trim();
            TOKEN_SESSION_MAP.remove(cleanToken);
        }
        response.put("success", true);
        response.put("message", "已安全退出");
        return response;
    }

    public static AdminUserEntity getAdminByToken(String token) {
        if (token == null || token.isEmpty()) return null;
        String cleanToken = token.replace("Bearer ", "").trim();
        return TOKEN_SESSION_MAP.get(cleanToken);
    }
}
