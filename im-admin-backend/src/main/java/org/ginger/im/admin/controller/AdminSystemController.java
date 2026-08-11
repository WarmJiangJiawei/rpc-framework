package org.ginger.im.admin.controller;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.storage.entity.AdminUserEntity;
import org.ginger.im.storage.repository.AdminUserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Slf4j
@RestController
@RequestMapping("/api/admin/system")
@CrossOrigin(origins = "*")
public class AdminSystemController {

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Data
    public static class CreateAdminRequest {
        private String username;
        private String password;
        private String nickname;
        private String role;
    }

    /**
     * 1. 查询控制台管理员列表 (100% 纯 JPA)
     */
    @GetMapping("/admin-users")
    public Map<String, Object> getAdminUsers() {
        Map<String, Object> response = new HashMap<>();
        try {
            List<AdminUserEntity> admins = adminUserRepository.findAll();
            response.put("success", true);
            response.put("admins", admins);
            return response;
        } catch (Exception e) {
            log.error("查询管理员列表异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "查询管理员列表失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 2. 创建新控制台管理员 (100% 纯 JPA)
     */
    @PostMapping("/create-admin")
    public Map<String, Object> createAdmin(@RequestBody CreateAdminRequest req) {
        Map<String, Object> response = new HashMap<>();
        try {
            if (req == null || req.getUsername() == null || req.getPassword() == null) {
                response.put("success", false);
                response.put("message", "账号与密码不能为空");
                return response;
            }

            String username = req.getUsername().trim();
            if (adminUserRepository.existsByUsername(username)) {
                response.put("success", false);
                response.put("message", "管理员账号已存在，请换一个用户名");
                return response;
            }

            AdminUserEntity newAdmin = AdminUserEntity.builder()
                    .username(username)
                    .password(req.getPassword().trim())
                    .nickname((req.getNickname() != null && !req.getNickname().trim().isEmpty()) ? req.getNickname().trim() : username)
                    .role((req.getRole() != null && !req.getRole().trim().isEmpty()) ? req.getRole().trim() : "AUDITOR")
                    .status(1)
                    .createdTime(new Date())
                    .build();

            adminUserRepository.save(newAdmin);

            log.info("[AdminSystem] 创建新控制台管理员账号: {}", username);

            response.put("success", true);
            response.put("message", "管理员账号创建成功！");
            return response;

        } catch (Exception e) {
            log.error("创建管理员异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "创建管理员失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 3. 冻结 / 解冻控制台管理员 (100% 纯 JPA)
     */
    @PostMapping("/toggle-admin-status")
    public Map<String, Object> toggleAdminStatus(
            @RequestParam("adminId") Long adminId,
            @RequestParam("status") Integer status) {

        Map<String, Object> response = new HashMap<>();
        try {
            Optional<AdminUserEntity> aOpt = adminUserRepository.findById(adminId);
            if (aOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "管理员账号不存在");
                return response;
            }

            AdminUserEntity admin = aOpt.get();
            if ("admin".equals(admin.getUsername()) && status == 0) {
                response.put("success", false);
                response.put("message", "超级管理员主账号不允许被禁用");
                return response;
            }

            admin.setStatus(status);
            adminUserRepository.save(admin);

            response.put("success", true);
            response.put("message", status == 1 ? "管理员账号已启" : "管理员账号已禁用");
            return response;

        } catch (Exception e) {
            log.error("变更管理员状态异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "状态变更失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 4. 获取角色权限配置元数据
     */
    @GetMapping("/roles")
    public Map<String, Object> getRoles() {
        Map<String, Object> response = new HashMap<>();
        List<Map<String, Object>> roles = new ArrayList<>();

        Map<String, Object> r1 = new HashMap<>();
        r1.put("code", "SUPER_ADMIN");
        r1.put("name", "超级管理员");
        r1.put("desc", "拥有全站大盘、用户治理、留存工具、群组维护及系统权限的所有操作权");
        r1.put("permissionCount", 18);
        roles.add(r1);

        Map<String, Object> r2 = new HashMap<>();
        r2.put("code", "AUDITOR");
        r2.put("name", "风控审计员");
        r2.put("desc", "可调阅单聊/群聊消息日志审计与历史对话上下文，无法删除解散群组");
        r2.put("permissionCount", 8);
        roles.add(r2);

        Map<String, Object> r3 = new HashMap<>();
        r3.put("code", "RETENTION_OPERATOR");
        r3.put("name", "运营留存专员");
        r3.put("desc", "主要负责使用自动加好友与自动拉群工具实施新用户留存动作");
        r3.put("permissionCount", 6);
        roles.add(r3);

        response.put("success", true);
        response.put("roles", roles);
        return response;
    }
}
