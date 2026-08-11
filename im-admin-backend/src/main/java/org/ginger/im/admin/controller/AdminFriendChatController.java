package org.ginger.im.admin.controller;

import lombok.extern.slf4j.Slf4j;
import org.ginger.im.storage.entity.FriendEntity;
import org.ginger.im.storage.entity.MessageEntity;
import org.ginger.im.storage.entity.UserEntity;
import org.ginger.im.storage.repository.FriendRepository;
import org.ginger.im.storage.repository.MessageRepository;
import org.ginger.im.storage.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Slf4j
@RestController
@RequestMapping("/api/admin/im/friend-chat")
@CrossOrigin(origins = "*")
public class AdminFriendChatController {

    @Autowired
    private FriendRepository friendRepository;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private UserRepository userRepository;

    /**
     * 1. 好友关系网列表检索 (100% 纯 JPA)
     */
    @GetMapping("/relationships")
    public Map<String, Object> getRelationships(
            @RequestParam(value = "userId", required = false) String userId,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {

        Map<String, Object> response = new HashMap<>();
        try {
            PageRequest pageable = PageRequest.of(Math.max(0, page - 1), size);
            Page<FriendEntity> friendPage = friendRepository.searchRelationships(userId, pageable);

            List<Map<String, Object>> relationships = new ArrayList<>();
            for (FriendEntity f : friendPage.getContent()) {
                Map<String, Object> item = new HashMap<>();
                item.put("id", f.getId());
                item.put("userId", f.getUserId());
                item.put("friendId", f.getFriendId());
                item.put("remark", f.getRemark());
                item.put("createdTime", f.getCreateTime());

                Optional<UserEntity> u1 = userRepository.findByUserId(f.getUserId());
                item.put("userNickname", u1.map(u -> u.getNickname() != null ? u.getNickname() : f.getUserId()).orElse(f.getUserId()));

                Optional<UserEntity> u2 = userRepository.findByUserId(f.getFriendId());
                item.put("friendNickname", u2.map(u -> u.getNickname() != null ? u.getNickname() : f.getFriendId()).orElse(f.getFriendId()));

                relationships.add(item);
            }

            response.put("success", true);
            response.put("total", friendPage.getTotalElements());
            response.put("relationships", relationships);
            return response;

        } catch (Exception e) {
            log.error("查询好友关系列表异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 2. 私聊 (1:1) 消息日志审计查询 (100% 纯 JPA)
     */
    @GetMapping("/messages")
    public Map<String, Object> getPrivateChatMessages(
            @RequestParam(value = "user1", required = false) String user1,
            @RequestParam(value = "user2", required = false) String user2,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {

        Map<String, Object> response = new HashMap<>();
        try {
            PageRequest pageable = PageRequest.of(Math.max(0, page - 1), size);
            Page<MessageEntity> msgPage = messageRepository.searchPrivateMessages(user1, user2, keyword, pageable);

            List<Map<String, Object>> messages = new ArrayList<>();
            for (MessageEntity m : msgPage.getContent()) {
                Map<String, Object> item = new HashMap<>();
                item.put("id", m.getId());
                item.put("msgId", m.getMsgId());
                item.put("senderId", m.getSenderId());
                item.put("receiverId", m.getReceiverId());
                item.put("content", m.getContent());
                item.put("msgType", m.getMsgType());
                item.put("status", m.getStatus());
                item.put("createdTime", m.getCreatedTime());

                Optional<UserEntity> u1 = userRepository.findByUserId(m.getSenderId());
                item.put("senderNickname", u1.map(u -> u.getNickname() != null ? u.getNickname() : m.getSenderId()).orElse(m.getSenderId()));
                item.put("senderAvatar", u1.map(UserEntity::getAvatar).orElse(""));

                Optional<UserEntity> u2 = userRepository.findByUserId(m.getReceiverId());
                item.put("receiverNickname", u2.map(u -> u.getNickname() != null ? u.getNickname() : m.getReceiverId()).orElse(m.getReceiverId()));
                item.put("receiverAvatar", u2.map(UserEntity::getAvatar).orElse(""));

                messages.add(item);
            }

            response.put("success", true);
            response.put("total", msgPage.getTotalElements());
            response.put("messages", messages);
            return response;

        } catch (Exception e) {
            log.error("审计查询私聊消息日志异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "查询私聊消息日志失败: " + e.getMessage());
            return response;
        }
    }
}
