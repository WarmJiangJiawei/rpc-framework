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

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GroupController.class);

    @Autowired
    private GroupRepository groupRepository;

    @Autowired
    private GroupMemberRepository groupMemberRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Autowired(required = false)
    private org.redisson.api.RedissonClient redissonClient;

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

            // 自动修补已存在的表结构，保证 id 字段具有 AUTO_INCREMENT 自增属性
            try {
                jdbcTemplate.execute("ALTER TABLE `im_group` MODIFY COLUMN `id` BIGINT NOT NULL AUTO_INCREMENT");
            } catch (Exception ex) {}
            try {
                jdbcTemplate.execute("ALTER TABLE `im_group_member` MODIFY COLUMN `id` BIGINT NOT NULL AUTO_INCREMENT");
            } catch (Exception ex) {}
            try {
                jdbcTemplate.execute("ALTER TABLE `im_user` MODIFY COLUMN `id` BIGINT NOT NULL AUTO_INCREMENT");
            } catch (Exception ex) {}
            try {
                jdbcTemplate.execute("ALTER TABLE `im_group` ADD COLUMN `is_muted` TINYINT DEFAULT 0 COMMENT '0-正常, 1-禁言'");
            } catch (Exception ex) {}
            try {
                jdbcTemplate.execute("ALTER TABLE `im_group` ADD COLUMN `ai_summary_threshold` INT DEFAULT 50 COMMENT 'AI摘要未读触发门槛'");
            } catch (Exception ex) {}

            log.info("商业级群组表 im_group 与 im_group_member 自动初始化/检查修补成功");
        } catch (Exception e) {
            log.warn("初始化群组表降级: {}", e.getMessage());
        }
    }

    /**
     * 1. 创建群组
     */
    public static class CreateGroupRequest {
        private String groupId;
        private String ownerId;
        private String groupName;
        private List<String> initialMembers;

        public String getGroupId() { return groupId; }
        public void setGroupId(String groupId) { this.groupId = groupId; }
        public String getOwnerId() { return ownerId; }
        public void setOwnerId(String ownerId) { this.ownerId = ownerId; }
        public String getGroupName() { return groupName; }
        public void setGroupName(String groupName) { this.groupName = groupName; }
        public List<String> getInitialMembers() { return initialMembers; }
        public void setInitialMembers(List<String> initialMembers) { this.initialMembers = initialMembers; }
    }

    /**
     * 1. 创建群组 (微信 1:1 标杆逻辑: 输入群名/留空自动拼接好友昵称, 发起群聊需选至少 2 位好友，含群主共 3 人以上)
     */
    @PostMapping("/create")
    public Map<String, Object> createGroup(
            @RequestParam(value = "groupId", required = false) String groupIdParam,
            @RequestParam(value = "ownerId", required = false) String ownerIdParam,
            @RequestParam(value = "groupName", required = false) String groupNameParam,
            @RequestBody(required = false) CreateGroupRequest requestDto) {

        Map<String, Object> response = new HashMap<>();

        String groupId = (requestDto != null && requestDto.getGroupId() != null) ? requestDto.getGroupId() : groupIdParam;
        String ownerId = (requestDto != null && requestDto.getOwnerId() != null) ? requestDto.getOwnerId() : ownerIdParam;
        String groupName = (requestDto != null && requestDto.getGroupName() != null) ? requestDto.getGroupName() : groupNameParam;
        List<String> initialMembers = (requestDto != null && requestDto.getInitialMembers() != null) ? requestDto.getInitialMembers() : null;

        if (ownerId == null || ownerId.trim().isEmpty()) {
            response.put("success", false);
            response.put("message", "群主账号不能为空");
            return response;
        }

        // 微信规则：发起群聊除群主外至少选择 2 位好友 (总人数 >= 3 人)
        if (initialMembers == null || initialMembers.stream().filter(m -> m != null && !m.trim().isEmpty() && !m.equals(ownerId)).count() < 2) {
            response.put("success", false);
            response.put("message", "发起群聊至少需要选择 2 位好友 (含群主共 3 人以上)");
            return response;
        }

        org.redisson.api.RLock lock = null;
        if (redissonClient != null) {
            lock = redissonClient.getLock("im:lock:group:create:" + ownerId);
            try {
                if (!lock.tryLock(3, 10, java.util.concurrent.TimeUnit.SECONDS)) {
                    response.put("success", false);
                    response.put("message", "并发建群请求处理中，请稍后再试");
                    return response;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        try {
            String finalGroupId = (groupId != null && !groupId.trim().isEmpty()) 
                    ? groupId.trim() 
                    : "group_" + System.currentTimeMillis();

            if (groupRepository.existsByGroupId(finalGroupId)) {
                response.put("success", false);
                response.put("message", "该群组 ID 已存在");
                return response;
            }

            // 获取群主昵称
            Optional<UserEntity> ownerOpt = userRepository.findByUserId(ownerId);
            String ownerNickname = ownerOpt.map(u -> (u.getNickname() != null && !u.getNickname().isEmpty()) ? u.getNickname() : ownerId).orElse(ownerId);

            // 过滤并收集拉入的好友 ID 及昵称
            List<String> memberIds = new ArrayList<>();
            memberIds.add(ownerId);

            List<String> memberNames = new ArrayList<>();
            memberNames.add(ownerNickname);

            if (initialMembers != null && !initialMembers.isEmpty()) {
                for (String memberId : initialMembers) {
                    if (memberId != null && !memberId.trim().isEmpty() && !memberId.equals(ownerId) && !memberIds.contains(memberId)) {
                        memberIds.add(memberId.trim());
                        Optional<UserEntity> uOpt = userRepository.findByUserId(memberId.trim());
                        String nick = uOpt.map(u -> (u.getNickname() != null && !u.getNickname().isEmpty()) ? u.getNickname() : memberId).orElse(memberId);
                        memberNames.add(nick);
                    }
                }
            }

            // 若未填写群名称，按微信逻辑自动拼接昵称（如 "张三、李四、王五"）
            String finalName;
            if (groupName != null && !groupName.trim().isEmpty()) {
                finalName = groupName.trim();
            } else {
                finalName = String.join("、", memberNames);
                if (finalName.length() > 50) {
                    finalName = finalName.substring(0, 47) + "...";
                }
            }

            String defaultAvatar = "https://api.dicebear.com/7.x/identicon/svg?seed=" + finalGroupId;

            GroupEntity group = GroupEntity.builder()
                    .groupId(finalGroupId)
                    .groupName(finalName)
                    .avatar(defaultAvatar)
                    .ownerId(ownerId)
                    .announcement("欢迎加入群聊！请遵守本群规范。")
                    .build();

            try {
                groupRepository.save(group);
            } catch (Exception ex) {
                log.warn("保存 im_group 发生异常，尝试自动修补自增主键属性后重试: {}", ex.getMessage());
                try {
                    jdbcTemplate.execute("ALTER TABLE `im_group` MODIFY COLUMN `id` BIGINT NOT NULL AUTO_INCREMENT");
                } catch (Exception e2) {}
                groupRepository.save(group);
            }

            // 保存群主 (role = 2) 与成员 (role = 0)
            List<Map<String, Object>> memberDetails = new ArrayList<>();
            for (String mId : memberIds) {
                int role = mId.equals(ownerId) ? 2 : 0;
                GroupMemberEntity gm = GroupMemberEntity.builder()
                        .groupId(finalGroupId)
                        .userId(mId)
                        .role(role)
                        .build();
                try {
                    groupMemberRepository.save(gm);
                } catch (Exception ex) {
                    try {
                        jdbcTemplate.execute("ALTER TABLE `im_group_member` MODIFY COLUMN `id` BIGINT NOT NULL AUTO_INCREMENT");
                    } catch (Exception e2) {}
                    groupMemberRepository.save(gm);
                }

                Map<String, Object> mMap = new HashMap<>();
                mMap.put("userId", mId);
                mMap.put("role", role);
                Optional<UserEntity> uOpt = userRepository.findByUserId(mId);
                mMap.put("nickname", uOpt.map(u -> u.getNickname() != null ? u.getNickname() : mId).orElse(mId));
                mMap.put("avatar", uOpt.map(u -> u.getAvatar() != null ? u.getAvatar() : "").orElse(""));
                memberDetails.add(mMap);
            }

            // 写入建群系统通知消息进 im_message_hot
            try {
                String invitedStr = memberNames.size() > 1 
                        ? String.join("、", memberNames.subList(1, memberNames.size()))
                        : "";
                String noticeText = invitedStr.isEmpty() 
                        ? ownerNickname + " 创建了群聊"
                        : ownerNickname + " 邀请了 \"" + invitedStr + "\" 加入了群聊";

                jdbcTemplate.update("""
                    INSERT INTO im_message_hot (sender_id, receiver_id, content, msg_type, status, created_time)
                    VALUES ('system', ?, ?, 99, 1, NOW())
                """, finalGroupId, noticeText);
            } catch (Exception ex) {
                log.warn("写入建群系统提示消息降级: {}", ex.getMessage());
            }

            log.info("微信风格群组创建成功：[{}] 名称: [{}] 群主: [{}] 成员数: {}", finalGroupId, finalName, ownerId, memberIds.size());

            response.put("success", true);
            response.put("groupId", finalGroupId);
            response.put("groupName", finalName);
            response.put("avatar", defaultAvatar);
            response.put("ownerId", ownerId);
            response.put("announcement", group.getAnnouncement());
            response.put("members", memberDetails);
            response.put("message", "群组创建成功");
            return response;

        } catch (Exception e) {
            log.error("创建群组异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "创建群组失败: " + e.getMessage());
            return response;
        } finally {
            if (lock != null && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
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
        response.put("isMuted", group.getIsMuted() != null ? group.getIsMuted() : 0);
        response.put("aiSummaryThreshold", group.getAiSummaryThreshold() != null ? group.getAiSummaryThreshold() : 50);

        // 查询数据库中真实记录的群成员详细信息
        List<GroupMemberEntity> memberEntities = groupMemberRepository.findByGroupId(groupId);
        List<Map<String, Object>> members = new ArrayList<>();

        for (GroupMemberEntity m : memberEntities) {
            Map<String, Object> mMap = new HashMap<>();
            mMap.put("userId", m.getUserId());
            mMap.put("role", m.getRole()); // 0-普通成员, 1-管理员, 2-群主

            Optional<UserEntity> uOpt = userRepository.findByUserId(m.getUserId());
            String nickname = uOpt.map(u -> (u.getNickname() != null && !u.getNickname().isEmpty()) ? u.getNickname() : m.getUserId()).orElse(m.getUserId());
            String avatarUrl = uOpt.map(u -> (u.getAvatar() != null && !u.getAvatar().trim().isEmpty()) ? u.getAvatar() : "").orElse("");

            mMap.put("nickname", nickname);
            mMap.put("avatar", avatarUrl);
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

    /**
     * 6. 获取当前用户加入的所有群聊列表
     */
    @GetMapping("/my-groups")
    public Map<String, Object> getMyGroups(@RequestParam("userId") String userId) {
        Map<String, Object> response = new HashMap<>();
        if (userId == null || userId.trim().isEmpty()) {
            response.put("success", false);
            response.put("message", "用户账号不能为空");
            return response;
        }

        try {
            List<GroupMemberEntity> memberships = groupMemberRepository.findByUserId(userId.trim());
            List<Map<String, Object>> resultGroups = new ArrayList<>();

            for (GroupMemberEntity m : memberships) {
                Optional<GroupEntity> gOpt = groupRepository.findByGroupId(m.getGroupId());
                if (gOpt.isPresent()) {
                    GroupEntity g = gOpt.get();
                    Map<String, Object> gMap = new HashMap<>();
                    gMap.put("groupId", g.getGroupId());
                    gMap.put("groupName", g.getGroupName());
                    gMap.put("avatar", g.getAvatar() != null ? g.getAvatar() : "https://api.dicebear.com/7.x/identicon/svg?seed=" + g.getGroupId());
                    gMap.put("ownerId", g.getOwnerId());
                    gMap.put("announcement", g.getAnnouncement() != null ? g.getAnnouncement() : "暂无群公告");

                    // 查询群成员
                    List<GroupMemberEntity> mEntities = groupMemberRepository.findByGroupId(g.getGroupId());
                    List<Map<String, Object>> members = new ArrayList<>();
                    List<String> memberIds = new ArrayList<>();
                    for (GroupMemberEntity mem : mEntities) {
                        memberIds.add(mem.getUserId());
                        Map<String, Object> memMap = new HashMap<>();
                        memMap.put("userId", mem.getUserId());
                        memMap.put("role", mem.getRole());
                        Optional<UserEntity> uOpt = userRepository.findByUserId(mem.getUserId());
                        memMap.put("nickname", uOpt.map(u -> u.getNickname() != null ? u.getNickname() : mem.getUserId()).orElse(mem.getUserId()));
                        memMap.put("avatar", uOpt.map(u -> u.getAvatar() != null ? u.getAvatar() : "").orElse(""));
                        members.add(memMap);
                    }
                    gMap.put("memberCount", members.size());
                    gMap.put("members", members);
                    gMap.put("memberIds", memberIds);
                    resultGroups.add(gMap);
                }
            }

            response.put("success", true);
            response.put("groups", resultGroups);
            return response;

        } catch (Exception e) {
            log.error("获取我的群聊列表失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "获取群聊列表失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 7. 批量邀请好友进群 (微信 1:1 标杆逻辑：直接拉入，无需确认)
     */
    @PostMapping("/add-members")
    public Map<String, Object> addMembers(
            @RequestParam("groupId") String groupId,
            @RequestParam("operatorId") String operatorId,
            @RequestBody List<String> memberIds) {

        Map<String, Object> response = new HashMap<>();
        try {
            if (!groupRepository.existsByGroupId(groupId)) {
                response.put("success", false);
                response.put("message", "群组不存在");
                return response;
            }

            Optional<UserEntity> opOpt = userRepository.findByUserId(operatorId);
            String opName = opOpt.map(u -> u.getNickname() != null ? u.getNickname() : operatorId).orElse(operatorId);

            List<String> addedNames = new ArrayList<>();
            for (String memberId : memberIds) {
                if (memberId != null && !memberId.trim().isEmpty() && !groupMemberRepository.existsByGroupIdAndUserId(groupId, memberId.trim())) {
                    groupMemberRepository.save(GroupMemberEntity.builder()
                            .groupId(groupId)
                            .userId(memberId.trim())
                            .role(0)
                            .build());

                    Optional<UserEntity> uOpt = userRepository.findByUserId(memberId.trim());
                    addedNames.add(uOpt.map(u -> u.getNickname() != null ? u.getNickname() : memberId.trim()).orElse(memberId.trim()));
                }
            }

            if (!addedNames.isEmpty()) {
                String noticeText = opName + " 邀请了 \"" + String.join("、", addedNames) + "\" 加入了群聊";
                try {
                    jdbcTemplate.update("""
                        INSERT INTO im_message_hot (sender_id, receiver_id, content, msg_type, status, created_time)
                        VALUES ('system', ?, ?, 99, 1, NOW())
                    """, groupId, noticeText);
                } catch (Exception ex) {}
            }

            response.put("success", true);
            response.put("message", "已拉入群聊");
            return response;

        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "拉人入群失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 8. 主动退出群聊
     */
    @PostMapping("/leave")
    public Map<String, Object> leaveGroup(
            @RequestParam("groupId") String groupId,
            @RequestParam("userId") String userId) {

        Map<String, Object> response = new HashMap<>();
        try {
            Optional<GroupMemberEntity> memOpt = groupMemberRepository.findByGroupIdAndUserId(groupId, userId);
            if (memOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "您不在该群组中");
                return response;
            }

            GroupMemberEntity mem = memOpt.get();
            groupMemberRepository.deleteByGroupIdAndUserId(groupId, userId);

            // 若群主退群，自动转让群主或解散群
            if (mem.getRole() == 2) {
                List<GroupMemberEntity> remainMembers = groupMemberRepository.findByGroupId(groupId);
                if (!remainMembers.isEmpty()) {
                    GroupMemberEntity newOwner = remainMembers.get(0);
                    newOwner.setRole(2);
                    groupMemberRepository.save(newOwner);

                    Optional<GroupEntity> gOpt = groupRepository.findByGroupId(groupId);
                    if (gOpt.isPresent()) {
                        GroupEntity g = gOpt.get();
                        g.setOwnerId(newOwner.getUserId());
                        groupRepository.save(g);
                    }
                } else {
                    groupRepository.findByGroupId(groupId).ifPresent(g -> groupRepository.delete(g));
                }
            }

            Optional<UserEntity> uOpt = userRepository.findByUserId(userId);
            String uName = uOpt.map(u -> u.getNickname() != null ? u.getNickname() : userId).orElse(userId);
            try {
                jdbcTemplate.update("""
                    INSERT INTO im_message_hot (sender_id, receiver_id, content, msg_type, status, created_time)
                    VALUES ('system', ?, ?, 99, 1, NOW())
                """, groupId, uName + " 退出了群聊");
            } catch (Exception ex) {}

            response.put("success", true);
            response.put("message", "已退出群聊");
            return response;

        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "退出群聊失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 9. 修改群聊名称
     */
    @PostMapping("/update-name")
    public Map<String, Object> updateGroupName(
            @RequestParam("groupId") String groupId,
            @RequestParam("operatorId") String operatorId,
            @RequestParam("groupName") String groupName) {

        Map<String, Object> response = new HashMap<>();
        try {
            Optional<GroupEntity> gOpt = groupRepository.findByGroupId(groupId);
            if (gOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "群组不存在");
                return response;
            }

            GroupEntity group = gOpt.get();
            group.setGroupName(groupName.trim());
            groupRepository.save(group);

            response.put("success", true);
            response.put("groupName", groupName.trim());
            response.put("message", "群名称已更新");
            return response;

        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "修改群名称失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 10. 转让群主
     */
    @PostMapping("/transfer-owner")
    public Map<String, Object> transferOwner(
            @RequestParam("groupId") String groupId,
            @RequestParam("currentOwnerId") String currentOwnerId,
            @RequestParam("newOwnerId") String newOwnerId) {

        Map<String, Object> response = new HashMap<>();
        try {
            Optional<GroupEntity> gOpt = groupRepository.findByGroupId(groupId);
            if (gOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "群组不存在");
                return response;
            }

            GroupEntity group = gOpt.get();
            if (!group.getOwnerId().equals(currentOwnerId)) {
                response.put("success", false);
                response.put("message", "权限不足，仅原群主可转让身份");
                return response;
            }

            // 变更 im_group 的 ownerId
            group.setOwnerId(newOwnerId);
            groupRepository.save(group);

            // 变更旧群主 role = 0，新群主 role = 2
            Optional<GroupMemberEntity> oldOwnerMember = groupMemberRepository.findByGroupIdAndUserId(groupId, currentOwnerId);
            oldOwnerMember.ifPresent(m -> {
                m.setRole(0);
                groupMemberRepository.save(m);
            });

            Optional<GroupMemberEntity> newOwnerMember = groupMemberRepository.findByGroupIdAndUserId(groupId, newOwnerId);
            newOwnerMember.ifPresent(m -> {
                m.setRole(2);
                groupMemberRepository.save(m);
            });

            log.info("群组 [{}] 群主转让成功: [{}] -> [{}]", groupId, currentOwnerId, newOwnerId);

            response.put("success", true);
            response.put("message", "群主转让成功");
            return response;
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "转让群主失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 11. 切换全员禁言状态
     */
    @PostMapping("/toggle-mute")
    public Map<String, Object> toggleMute(
            @RequestParam("groupId") String groupId,
            @RequestParam("operatorId") String operatorId,
            @RequestParam("isMuted") Integer isMuted) {

        Map<String, Object> response = new HashMap<>();
        try {
            Optional<GroupMemberEntity> opOpt = groupMemberRepository.findByGroupIdAndUserId(groupId, operatorId);
            if (opOpt.isEmpty() || opOpt.get().getRole() < 1) {
                response.put("success", false);
                response.put("message", "权限不足，仅群主或管理员可开启/关闭禁言");
                return response;
            }

            Optional<GroupEntity> gOpt = groupRepository.findByGroupId(groupId);
            if (gOpt.isPresent()) {
                GroupEntity group = gOpt.get();
                group.setIsMuted(isMuted);
                groupRepository.save(group);

                log.info("群组 [{}] 禁言状态切换为: {}", groupId, isMuted);
                response.put("success", true);
                response.put("isMuted", isMuted);
                response.put("message", isMuted == 1 ? "已开启全员禁言" : "已关闭全员禁言");
                return response;
            } else {
                response.put("success", false);
                response.put("message", "群组不存在");
                return response;
            }
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "切换禁言状态失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 12. 修改 AI 摘要触发门槛
     */
    @PostMapping("/update-ai-threshold")
    public Map<String, Object> updateAiThreshold(
            @RequestParam("groupId") String groupId,
            @RequestParam("operatorId") String operatorId,
            @RequestParam("threshold") Integer threshold) {

        Map<String, Object> response = new HashMap<>();
        try {
            Optional<GroupMemberEntity> opOpt = groupMemberRepository.findByGroupIdAndUserId(groupId, operatorId);
            if (opOpt.isEmpty() || opOpt.get().getRole() < 1) {
                response.put("success", false);
                response.put("message", "权限不足，仅群主或管理员可修改 AI 摘要门槛");
                return response;
            }

            Optional<GroupEntity> gOpt = groupRepository.findByGroupId(groupId);
            if (gOpt.isPresent()) {
                GroupEntity group = gOpt.get();
                group.setAiSummaryThreshold(threshold);
                groupRepository.save(group);

                log.info("群组 [{}] AI 摘要触发门槛更新为: ≥ {} 条", groupId, threshold);
                response.put("success", true);
                response.put("threshold", threshold);
                response.put("message", "已成功设置 AI 摘要触发门槛为 ≥ " + threshold + " 条");
                return response;
            } else {
                response.put("success", false);
                response.put("message", "群组不存在");
                return response;
            }
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "修改门槛失败: " + e.getMessage());
            return response;
        }
    }
}
