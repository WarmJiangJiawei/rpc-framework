package org.ginger.im.admin.controller;

import lombok.extern.slf4j.Slf4j;
import org.ginger.im.storage.entity.GroupEntity;
import org.ginger.im.storage.entity.GroupMemberEntity;
import org.ginger.im.storage.entity.MessageEntity;
import org.ginger.im.storage.entity.UserEntity;
import org.ginger.im.storage.repository.GroupMemberRepository;
import org.ginger.im.storage.repository.GroupRepository;
import org.ginger.im.storage.repository.MessageRepository;
import org.ginger.im.storage.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Slf4j
@RestController
@RequestMapping("/api/admin/im/group-chat")
@CrossOrigin(origins = "*")
public class AdminGroupChatController {

    @Autowired
    private GroupRepository groupRepository;

    @Autowired
    private GroupMemberRepository groupMemberRepository;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private UserRepository userRepository;

    /**
     * 1. 全局群组列表检索 (100% 纯 JPA)
     */
    @GetMapping("/list")
    public Map<String, Object> getGroupList(
            @RequestParam(value = "query", required = false) String query,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {

        Map<String, Object> response = new HashMap<>();
        try {
            PageRequest pageable = PageRequest.of(Math.max(0, page - 1), size);
            Page<GroupEntity> groupPage = groupRepository.searchGroups(query, pageable);

            List<Map<String, Object>> groupList = new ArrayList<>();
            for (GroupEntity g : groupPage.getContent()) {
                long memberCount = groupMemberRepository.countByGroupId(g.getGroupId());

                Map<String, Object> item = new HashMap<>();
                item.put("id", g.getId());
                item.put("groupId", g.getGroupId());
                item.put("groupName", g.getGroupName());
                item.put("avatar", g.getAvatar());
                item.put("ownerId", g.getOwnerId());
                item.put("announcement", g.getAnnouncement() != null ? g.getAnnouncement() : "暂无公告");
                item.put("createdTime", g.getCreateTime());
                item.put("memberCount", memberCount);

                Optional<UserEntity> ownerOpt = userRepository.findByUserId(g.getOwnerId());
                item.put("ownerNickname", ownerOpt.map(u -> u.getNickname() != null ? u.getNickname() : g.getOwnerId()).orElse(g.getOwnerId()));

                groupList.add(item);
            }

            response.put("success", true);
            response.put("total", groupPage.getTotalElements());
            response.put("groups", groupList);
            return response;

        } catch (Exception e) {
            log.error("查询群组列表异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 2. 获取特定群组的所有成员列表 (100% 纯 JPA)
     */
    @GetMapping("/members")
    public Map<String, Object> getGroupMembers(@RequestParam("groupId") String groupId) {
        Map<String, Object> response = new HashMap<>();
        try {
            List<GroupMemberEntity> memberEntities = groupMemberRepository.findByGroupId(groupId.trim());
            List<Map<String, Object>> members = new ArrayList<>();

            for (GroupMemberEntity gm : memberEntities) {
                Map<String, Object> mItem = new HashMap<>();
                mItem.put("id", gm.getId());
                mItem.put("groupId", gm.getGroupId());
                mItem.put("userId", gm.getUserId());
                mItem.put("role", gm.getRole());
                mItem.put("joinTime", gm.getJoinTime());

                Optional<UserEntity> uOpt = userRepository.findByUserId(gm.getUserId());
                mItem.put("nickname", uOpt.map(u -> u.getNickname() != null ? u.getNickname() : gm.getUserId()).orElse(gm.getUserId()));
                mItem.put("avatar", uOpt.map(UserEntity::getAvatar).orElse(""));

                members.add(mItem);
            }

            response.put("success", true);
            response.put("members", members);
            return response;

        } catch (Exception e) {
            log.error("获取群成员异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "获取群成员失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 3. 群聊 (1:N) 消息日志审计查询 (100% 纯 JPA)
     */
    @GetMapping("/messages")
    public Map<String, Object> getGroupMessages(
            @RequestParam(value = "groupId", required = false) String groupId,
            @RequestParam(value = "senderId", required = false) String senderId,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {

        Map<String, Object> response = new HashMap<>();
        try {
            PageRequest pageable = PageRequest.of(Math.max(0, page - 1), size);
            Page<MessageEntity> msgPage = messageRepository.searchGroupMessages(groupId, senderId, keyword, pageable);

            List<Map<String, Object>> messages = new ArrayList<>();
            for (MessageEntity m : msgPage.getContent()) {
                Map<String, Object> item = new HashMap<>();
                item.put("id", m.getId());
                item.put("msgId", m.getMsgId());
                item.put("senderId", m.getSenderId());
                item.put("groupId", m.getReceiverId());
                item.put("content", m.getContent());
                item.put("msgType", m.getMsgType());
                item.put("status", m.getStatus());
                item.put("createdTime", m.getCreatedTime());

                Optional<UserEntity> uOpt = userRepository.findByUserId(m.getSenderId());
                item.put("senderNickname", uOpt.map(u -> u.getNickname() != null ? u.getNickname() : m.getSenderId()).orElse(m.getSenderId()));
                item.put("senderAvatar", uOpt.map(UserEntity::getAvatar).orElse(""));

                Optional<GroupEntity> gOpt = groupRepository.findByGroupId(m.getReceiverId());
                item.put("groupName", gOpt.map(GroupEntity::getGroupName).orElse(m.getReceiverId()));

                messages.add(item);
            }

            response.put("success", true);
            response.put("total", msgPage.getTotalElements());
            response.put("messages", messages);
            return response;

        } catch (Exception e) {
            log.error("审计查询群聊消息日志异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "查询群消息日志失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 4. 修改群公告 (100% 纯 JPA)
     */
    @PostMapping("/update-announcement")
    public Map<String, Object> updateAnnouncement(
            @RequestParam("groupId") String groupId,
            @RequestParam("announcement") String announcement) {

        Map<String, Object> response = new HashMap<>();
        try {
            Optional<GroupEntity> gOpt = groupRepository.findByGroupId(groupId.trim());
            if (gOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "群组不存在");
                return response;
            }

            GroupEntity group = gOpt.get();
            group.setAnnouncement(announcement.trim());
            groupRepository.save(group);

            log.info("管理员更新了群组 [{}] 的群公告", groupId);

            response.put("success", true);
            response.put("message", "群公告已更新");
            return response;

        } catch (Exception e) {
            log.error("更新群公告异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "更新群公告失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 5. 强行将成员移出群聊 (100% 纯 JPA)
     */
    @PostMapping("/remove-member")
    public Map<String, Object> removeMember(
            @RequestParam("groupId") String groupId,
            @RequestParam("userId") String userId) {

        Map<String, Object> response = new HashMap<>();
        try {
            groupMemberRepository.deleteByGroupIdAndUserId(groupId.trim(), userId.trim());

            log.info("管理员强行将成员 [{}] 移出了群组 [{}]", userId, groupId);

            response.put("success", true);
            response.put("message", "已成功将成员移出本群");
            return response;

        } catch (Exception e) {
            log.error("移出群成员异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "移出成员失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 6. 调整群成员角色身份 (100% 纯 JPA)
     */
    @PostMapping("/update-member-role")
    public Map<String, Object> updateMemberRole(
            @RequestParam("groupId") String groupId,
            @RequestParam("userId") String userId,
            @RequestParam("role") Integer role) {

        Map<String, Object> response = new HashMap<>();
        try {
            Optional<GroupMemberEntity> gmOpt = groupMemberRepository.findByGroupIdAndUserId(groupId.trim(), userId.trim());
            if (gmOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "群成员不存在");
                return response;
            }

            GroupMemberEntity gm = gmOpt.get();
            gm.setRole(role);
            groupMemberRepository.save(gm);

            log.info("管理员变更了群组 [{}] 成员 [{}] 的角色身份为: {}", groupId, userId, role);

            response.put("success", true);
            response.put("message", "成员身份角色已更新");
            return response;

        } catch (Exception e) {
            log.error("变更群成员角色异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "更新角色失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 7. 管理员强制解散群组 (100% 纯 JPA)
     */
    @PostMapping("/disband")
    public Map<String, Object> disbandGroup(@RequestParam("groupId") String groupId) {
        Map<String, Object> response = new HashMap<>();
        try {
            groupMemberRepository.deleteByGroupId(groupId.trim());
            groupRepository.findByGroupId(groupId.trim()).ifPresent(g -> groupRepository.delete(g));

            log.info("管理员解散了群组 [{}]", groupId);

            response.put("success", true);
            response.put("message", "群组已成功解散并清理成员");
            return response;

        } catch (Exception e) {
            log.error("解散群组异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "解散群组失败: " + e.getMessage());
            return response;
        }
    }
}
