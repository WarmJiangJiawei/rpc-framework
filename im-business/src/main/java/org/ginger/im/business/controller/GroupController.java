package org.ginger.im.business.controller;

import lombok.extern.slf4j.Slf4j;
import org.ginger.im.storage.entity.GroupEntity;
import org.ginger.im.storage.entity.GroupMemberEntity;
import org.ginger.im.storage.entity.UserEntity;
import org.ginger.im.storage.repository.GroupMemberRepository;
import org.ginger.im.storage.repository.GroupRepository;
import org.ginger.im.storage.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 商业级群组深度管理 REST Controller
 * 支持群成员角色（普通成员/管理员/群主）、拉人入群、剔除成员、群公告发布与更新
 *
 * @author ginger
 */
@Slf4j
@RestController
@RequestMapping("/api/business/group")
public class GroupController {

    @Autowired
    private GroupRepository groupRepository;

    @Autowired
    private GroupMemberRepository groupMemberRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @jakarta.annotation.PostConstruct
    public void ensureGroupTablesExist() {
        try {
            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS `im_group` (
                  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
                  `group_id` VARCHAR(64) NOT NULL COMMENT '群组唯一 ID',
                  `group_name` VARCHAR(128) NOT NULL COMMENT '群组名称',
                  `avatar` VARCHAR(255) DEFAULT NULL COMMENT '群头像 URL',
                  `owner_id` VARCHAR(64) NOT NULL COMMENT '群主账号 ID',
                  `announcement` TEXT DEFAULT NULL COMMENT '群公告内容',
                  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  PRIMARY KEY (`id`),
                  UNIQUE KEY `uk_group_id` (`group_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
            """);

            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS `im_group_member` (
                  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
                  `group_id` VARCHAR(64) NOT NULL COMMENT '群组 ID',
                  `user_id` VARCHAR(64) NOT NULL COMMENT '成员账号 ID',
                  `role` TINYINT NOT NULL DEFAULT 0 COMMENT '角色: 0-普通成员, 1-管理员, 2-群主',
                  `join_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '入群时间',
                  PRIMARY KEY (`id`),
                  UNIQUE KEY `uk_group_user` (`group_id`, `user_id`),
                  KEY `idx_group_id` (`group_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
            """);
            log.info("商业级群组表 im_group 与 im_group_member 自动初始化/检查成功");
        } catch (Exception e) {
            log.warn("初始化群组表降级: {}", e.getMessage());
        }
    }

    /**
     * 1. 创建群组
     */
    @PostMapping("/create")
    public Map<String, Object> createGroup(
            @RequestParam("groupId") String groupId,
            @RequestParam("ownerId") String ownerId,
            @RequestParam(value = "groupName", required = false) String groupName,
            @RequestBody(required = false) List<String> initialMembers) {

        Map<String, Object> response = new HashMap<>();
        if (groupId == null || groupId.trim().isEmpty() || ownerId == null || ownerId.trim().isEmpty()) {
            response.put("success", false);
            response.put("message", "群组 ID 与群主账号不能为空");
            return response;
        }

        try {
            if (groupRepository.existsByGroupId(groupId)) {
                response.put("success", false);
                response.put("message", "该群组 ID 已存在");
                return response;
            }

            String finalName = (groupName != null && !groupName.trim().isEmpty()) ? groupName : "群聊_" + groupId;
            String defaultAvatar = "https://api.dicebear.com/7.x/identicon/svg?seed=" + groupId;

            GroupEntity group = GroupEntity.builder()
                    .groupId(groupId)
                    .groupName(finalName)
                    .avatar(defaultAvatar)
                    .ownerId(ownerId)
                    .announcement("欢迎加入群聊！请遵守本群规范。")
                    .build();

            groupRepository.save(group);

            // 保存群主 (role = 2)
            groupMemberRepository.save(GroupMemberEntity.builder()
                    .groupId(groupId)
                    .userId(ownerId)
                    .role(2) // 2-群主
                    .build());

            // 批量保存初始群成员
            if (initialMembers != null && !initialMembers.isEmpty()) {
                for (String memberId : initialMembers) {
                    if (!memberId.equals(ownerId) && !groupMemberRepository.existsByGroupIdAndUserId(groupId, memberId)) {
                        groupMemberRepository.save(GroupMemberEntity.builder()
                                .groupId(groupId)
                                .userId(memberId)
                                .role(0) // 0-普通成员
                                .build());
                    }
                }
            }

            log.info("群组创建成功：[{}] 群主: [{}] 成员数: {}", groupId, ownerId, (initialMembers != null ? initialMembers.size() : 1));

            response.put("success", true);
            response.put("groupId", groupId);
            response.put("groupName", finalName);
            response.put("message", "群组创建成功");
            return response;

        } catch (Exception e) {
            log.error("创建群组异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "创建群组失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 2. 获取群详细信息与完整成员列表
     */
    @GetMapping("/detail")
    public Map<String, Object> getGroupDetail(@RequestParam("groupId") String groupId) {
        Map<String, Object> response = new HashMap<>();
        Optional<GroupEntity> groupOpt = groupRepository.findByGroupId(groupId);

        if (groupOpt.isEmpty()) {
            response.put("success", false);
            response.put("message", "群组不存在");
            return response;
        }

        GroupEntity group = groupOpt.get();
        response.put("groupId", group.getGroupId());
        response.put("groupName", group.getGroupName());
        response.put("avatar", group.getAvatar());
        response.put("ownerId", group.getOwnerId());
        response.put("announcement", group.getAnnouncement() != null ? group.getAnnouncement() : "暂无群公告");

        // 查询群成员详细信息
        List<GroupMemberEntity> memberEntities = groupMemberRepository.findByGroupId(groupId);
        List<Map<String, Object>> members = new ArrayList<>();

        for (GroupMemberEntity m : memberEntities) {
            Map<String, Object> mMap = new HashMap<>();
            mMap.put("userId", m.getUserId());
            mMap.put("role", m.getRole()); // 0-普通成员, 1-管理员, 2-群主

            Optional<UserEntity> uOpt = userRepository.findByUserId(m.getUserId());
            if (uOpt.isPresent()) {
                mMap.put("nickname", uOpt.get().getNickname() != null ? uOpt.get().getNickname() : m.getUserId());
                mMap.put("avatar", uOpt.get().getAvatar() != null ? uOpt.get().getAvatar() : "");
            } else {
                mMap.put("nickname", m.getUserId());
                mMap.put("avatar", "");
            }
            members.add(mMap);
        }

        response.put("success", true);
        response.put("members", members);
        return response;
    }

    /**
     * 3. 邀请成员入群
     */
    @PostMapping("/invite")
    public Map<String, Object> inviteMember(
            @RequestParam("groupId") String groupId,
            @RequestParam("userId") String userId) {

        Map<String, Object> response = new HashMap<>();
        try {
            if (!groupRepository.existsByGroupId(groupId)) {
                response.put("success", false);
                response.put("message", "群组不存在");
                return response;
            }

            if (groupMemberRepository.existsByGroupIdAndUserId(groupId, userId)) {
                response.put("success", false);
                response.put("message", "该用户已在群组中");
                return response;
            }

            groupMemberRepository.save(GroupMemberEntity.builder()
                    .groupId(groupId)
                    .userId(userId)
                    .role(0)
                    .build());

            log.info("用户 [{}] 成功加入群组 [{}]", userId, groupId);

            response.put("success", true);
            response.put("message", "入群成功");
            return response;

        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "邀请入群失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 4. 踢出群成员 (需校验操作人权限: 群主/管理员)
     */
    @PostMapping("/kick")
    public Map<String, Object> kickMember(
            @RequestParam("groupId") String groupId,
            @RequestParam("operatorId") String operatorId,
            @RequestParam("targetUserId") String targetUserId) {

        Map<String, Object> response = new HashMap<>();
        try {
            Optional<GroupMemberEntity> opOpt = groupMemberRepository.findByGroupIdAndUserId(groupId, operatorId);
            if (opOpt.isEmpty() || opOpt.get().getRole() < 1) { // 必须是管理员(1)或群主(2)
                response.put("success", false);
                response.put("message", "权限不足，仅群主或管理员可移出成员");
                return response;
            }

            Optional<GroupMemberEntity> targetOpt = groupMemberRepository.findByGroupIdAndUserId(groupId, targetUserId);
            if (targetOpt.isPresent() && targetOpt.get().getRole() >= opOpt.get().getRole()) {
                response.put("success", false);
                response.put("message", "无法移出权限高于或等于自身级别的成员");
                return response;
            }

            groupMemberRepository.deleteByGroupIdAndUserId(groupId, targetUserId);
            log.info("操作人 [{}] 将用户 [{}] 移出了群组 [{}]", operatorId, targetUserId, groupId);

            response.put("success", true);
            response.put("message", "已移出群成员");
            return response;

        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "移出成员失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 5. 修改/更新群公告 (需校验群主或管理员权限)
     */
    @PostMapping("/announcement/update")
    public Map<String, Object> updateAnnouncement(
            @RequestParam("groupId") String groupId,
            @RequestParam("operatorId") String operatorId,
            @RequestParam("announcement") String announcement) {

        Map<String, Object> response = new HashMap<>();
        try {
            Optional<GroupMemberEntity> opOpt = groupMemberRepository.findByGroupIdAndUserId(groupId, operatorId);
            if (opOpt.isEmpty() || opOpt.get().getRole() < 1) {
                response.put("success", false);
                response.put("message", "权限不足，仅群主或管理员可更新群公告");
                return response;
            }

            Optional<GroupEntity> groupOpt = groupRepository.findByGroupId(groupId);
            if (groupOpt.isPresent()) {
                GroupEntity group = groupOpt.get();
                group.setAnnouncement(announcement);
                groupRepository.save(group);

                log.info("操作人 [{}] 更新了群组 [{}] 的公告: {}", operatorId, groupId, announcement);

                response.put("success", true);
                response.put("announcement", announcement);
                response.put("message", "群公告更新成功");
                return response;
            } else {
                response.put("success", false);
                response.put("message", "群组不存在");
                return response;
            }

        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "更新群公告失败: " + e.getMessage());
            return response;
        }
    }
}
