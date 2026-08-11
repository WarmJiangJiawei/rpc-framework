package org.ginger.im.admin.controller;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.storage.entity.*;
import org.ginger.im.storage.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Slf4j
@RestController
@RequestMapping("/api/admin/rbac")
@CrossOrigin(origins = "*")
public class AdminRbacController {

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private AdminRoleRepository adminRoleRepository;

    @Autowired
    private AdminMenuRepository adminMenuRepository;

    @Autowired
    private AdminRoleMenuRepository adminRoleMenuRepository;

    // ==================== 1. 管理系统用户 (Admin User CRUD) ====================

    @GetMapping("/admin-users")
    public Map<String, Object> getAdminUsers() {
        Map<String, Object> response = new HashMap<>();
        try {
            List<AdminUserEntity> admins = adminUserRepository.findAll();
            List<Map<String, Object>> result = new ArrayList<>();
            for (AdminUserEntity u : admins) {
                Map<String, Object> item = new HashMap<>();
                item.put("id", u.getId());
                item.put("username", u.getUsername());
                item.put("nickname", u.getNickname());
                item.put("password", u.getPassword());
                item.put("roleCode", u.getRole());
                item.put("status", u.getStatus());
                item.put("createdTime", u.getCreatedTime());

                // 尝试查找关联角色名称
                Optional<AdminRoleEntity> rOpt = adminRoleRepository.findByRoleCode(u.getRole());
                item.put("roleName", rOpt.map(AdminRoleEntity::getRoleName).orElse(u.getRole()));
                result.add(item);
            }

            response.put("success", true);
            response.put("users", result);
            return response;
        } catch (Exception e) {
            log.error("查询管理系统用户列表异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
            return response;
        }
    }

    @PostMapping("/admin-users/save")
    public Map<String, Object> saveAdminUser(@RequestBody AdminUserEntity req) {
        Map<String, Object> response = new HashMap<>();
        try {
            if (req.getUsername() == null || req.getUsername().trim().isEmpty()) {
                response.put("success", false);
                response.put("message", "管理员登录账号不能为空");
                return response;
            }

            String username = req.getUsername().trim();

            if (req.getId() == null) {
                // 新增
                if (adminUserRepository.existsByUsername(username)) {
                    response.put("success", false);
                    response.put("message", "该管理员账号已存在，请重新输入");
                    return response;
                }
                req.setCreatedTime(new Date());
                if (req.getStatus() == null) req.setStatus(1);
                if (req.getRole() == null) req.setRole("AUDITOR");
                adminUserRepository.save(req);
                log.info("[RBAC] 新建管理系统用户 [{}] 成功", username);
            } else {
                // 编辑
                Optional<AdminUserEntity> existingOpt = adminUserRepository.findById(req.getId());
                if (existingOpt.isPresent()) {
                    AdminUserEntity existing = existingOpt.get();
                    existing.setNickname(req.getNickname());
                    if (req.getPassword() != null && !req.getPassword().trim().isEmpty()) {
                        existing.setPassword(req.getPassword().trim());
                    }
                    if (req.getRole() != null) existing.setRole(req.getRole());
                    if (req.getStatus() != null) existing.setStatus(req.getStatus());
                    adminUserRepository.save(existing);
                    log.info("[RBAC] 更新管理系统用户 [{}] 成功", username);
                }
            }

            response.put("success", true);
            response.put("message", "控制台管理员保存成功！");
            return response;
        } catch (Exception e) {
            log.error("保存管理员用户异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "保存失败: " + e.getMessage());
            return response;
        }
    }

    @DeleteMapping("/admin-users/{id}")
    public Map<String, Object> deleteAdminUser(@PathVariable("id") Long id) {
        Map<String, Object> response = new HashMap<>();
        try {
            Optional<AdminUserEntity> uOpt = adminUserRepository.findById(id);
            if (uOpt.isPresent()) {
                if ("admin".equals(uOpt.get().getUsername())) {
                    response.put("success", false);
                    response.put("message", "系统内置超级管理员主账号 [admin] 不允许删除");
                    return response;
                }
                adminUserRepository.deleteById(id);
                log.info("[RBAC] 删除管理系统用户 ID: {}", id);
            }
            response.put("success", true);
            response.put("message", "删除成功");
            return response;
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "删除失败: " + e.getMessage());
            return response;
        }
    }

    // ==================== 2. 角色管理 (Role CRUD & Menu Assignment) ====================

    @Data
    public static class SaveRoleRequest {
        private Long id;
        private String roleCode;
        private String roleName;
        private String description;
        private List<Long> menuIds;
    }

    @GetMapping("/roles")
    public Map<String, Object> getRoles() {
        Map<String, Object> response = new HashMap<>();
        try {
            List<AdminRoleEntity> roles = adminRoleRepository.findAll();
            List<Map<String, Object>> result = new ArrayList<>();
            for (AdminRoleEntity r : roles) {
                Map<String, Object> rMap = new HashMap<>();
                rMap.put("id", r.getId());
                rMap.put("roleCode", r.getRoleCode());
                rMap.put("roleName", r.getRoleName());
                rMap.put("description", r.getDescription());
                rMap.put("status", r.getStatus());
                rMap.put("createdTime", r.getCreatedTime());

                List<AdminRoleMenuEntity> rmList = adminRoleMenuRepository.findByRoleId(r.getId());
                List<Long> menuIds = new ArrayList<>();
                for (AdminRoleMenuEntity rm : rmList) {
                    menuIds.add(rm.getMenuId());
                }
                rMap.put("menuIds", menuIds);
                result.add(rMap);
            }

            response.put("success", true);
            response.put("roles", result);
            return response;
        } catch (Exception e) {
            log.error("查询角色列表异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "查询角色失败: " + e.getMessage());
            return response;
        }
    }

    @PostMapping("/roles/save")
    @Transactional
    public Map<String, Object> saveRole(@RequestBody SaveRoleRequest req) {
        Map<String, Object> response = new HashMap<>();
        try {
            if (req.getRoleCode() == null || req.getRoleName() == null) {
                response.put("success", false);
                response.put("message", "角色编码与角色名称不能为空");
                return response;
            }

            AdminRoleEntity role;
            if (req.getId() == null) {
                if (adminRoleRepository.existsByRoleCode(req.getRoleCode().trim())) {
                    response.put("success", false);
                    response.put("message", "角色编码已存在，请换一个");
                    return response;
                }
                role = AdminRoleEntity.builder()
                        .roleCode(req.getRoleCode().trim())
                        .roleName(req.getRoleName().trim())
                        .description(req.getDescription())
                        .status(1)
                        .createdTime(new Date())
                        .build();
            } else {
                Optional<AdminRoleEntity> rOpt = adminRoleRepository.findById(req.getId());
                if (rOpt.isEmpty()) {
                    response.put("success", false);
                    response.put("message", "目标角色不存在");
                    return response;
                }
                role = rOpt.get();
                role.setRoleName(req.getRoleName().trim());
                role.setDescription(req.getDescription());
            }

            role = adminRoleRepository.save(role);

            // 分配/重新绑定菜单权限
            if (req.getMenuIds() != null) {
                adminRoleMenuRepository.deleteByRoleId(role.getId());
                for (Long menuId : req.getMenuIds()) {
                    adminRoleMenuRepository.save(AdminRoleMenuEntity.builder()
                            .roleId(role.getId())
                            .menuId(menuId)
                            .build());
                }
            }

            log.info("[RBAC] 保存角色 [{}] 及其关联菜单权限成功", role.getRoleCode());

            response.put("success", true);
            response.put("message", "角色及其权限配置保存成功！");
            return response;
        } catch (Exception e) {
            log.error("保存角色异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "保存角色失败: " + e.getMessage());
            return response;
        }
    }

    @DeleteMapping("/roles/{id}")
    @Transactional
    public Map<String, Object> deleteRole(@PathVariable("id") Long id) {
        Map<String, Object> response = new HashMap<>();
        try {
            Optional<AdminRoleEntity> rOpt = adminRoleRepository.findById(id);
            if (rOpt.isPresent()) {
                if ("SUPER_ADMIN".equals(rOpt.get().getRoleCode())) {
                    response.put("success", false);
                    response.put("message", "内置超级管理员角色不可删除");
                    return response;
                }
                adminRoleMenuRepository.deleteByRoleId(id);
                adminRoleRepository.deleteById(id);
                log.info("[RBAC] 删除角色 ID: {}", id);
            }
            response.put("success", true);
            response.put("message", "角色已成功删除");
            return response;
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "删除失败: " + e.getMessage());
            return response;
        }
    }

    // ==================== 3. 菜单与权限节点管理 (Menu CRUD) ====================

    @GetMapping("/menus")
    public Map<String, Object> getMenus() {
        Map<String, Object> response = new HashMap<>();
        try {
            List<AdminMenuEntity> allMenus = adminMenuRepository.findAllByOrderBySortOrderAsc();
            List<Map<String, Object>> tree = buildMenuTree(0L, allMenus);
            response.put("success", true);
            response.put("menus", tree);
            response.put("rawList", allMenus);
            return response;
        } catch (Exception e) {
            log.error("查询菜单列表异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
            return response;
        }
    }

    @PostMapping("/menus/save")
    public Map<String, Object> saveMenu(@RequestBody AdminMenuEntity req) {
        Map<String, Object> response = new HashMap<>();
        try {
            if (req.getTitle() == null || req.getTitle().trim().isEmpty()) {
                response.put("success", false);
                response.put("message", "菜单名称不能为空");
                return response;
            }

            if (req.getParentId() == null) req.setParentId(0L);
            if (req.getSortOrder() == null) req.setSortOrder(0);
            if (req.getMenuType() == null) req.setMenuType(1);
            if (req.getId() == null) req.setCreatedTime(new Date());

            adminMenuRepository.save(req);
            log.info("[RBAC] 保存菜单节点 [{}] 成功", req.getTitle());

            response.put("success", true);
            response.put("message", "菜单节点保存成功！");
            return response;
        } catch (Exception e) {
            log.error("保存菜单异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "保存失败: " + e.getMessage());
            return response;
        }
    }

    @DeleteMapping("/menus/{id}")
    @Transactional
    public Map<String, Object> deleteMenu(@PathVariable("id") Long id) {
        Map<String, Object> response = new HashMap<>();
        try {
            adminMenuRepository.deleteByParentId(id);
            adminRoleMenuRepository.deleteByMenuId(id);
            adminMenuRepository.deleteById(id);
            log.info("[RBAC] 删除菜单节点 ID: {}", id);

            response.put("success", true);
            response.put("message", "菜单节点及其子节点已删除");
            return response;
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "删除失败: " + e.getMessage());
            return response;
        }
    }

    private List<Map<String, Object>> buildMenuTree(Long parentId, List<AdminMenuEntity> allMenus) {
        List<Map<String, Object>> children = new ArrayList<>();
        for (AdminMenuEntity m : allMenus) {
            if (Objects.equals(m.getParentId(), parentId)) {
                Map<String, Object> node = new HashMap<>();
                node.put("id", m.getId());
                node.put("parentId", m.getParentId());
                node.put("title", m.getTitle());
                node.put("path", m.getPath());
                node.put("component", m.getComponent());
                node.put("permCode", m.getPermCode());
                node.put("menuType", m.getMenuType());
                node.put("sortOrder", m.getSortOrder());

                List<Map<String, Object>> subChildren = buildMenuTree(m.getId(), allMenus);
                if (!subChildren.isEmpty()) {
                    node.put("children", subChildren);
                }
                children.add(node);
            }
        }
        return children;
    }
}
