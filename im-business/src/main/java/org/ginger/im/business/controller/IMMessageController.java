package org.ginger.im.business.controller;

import org.ginger.im.common.IMProtocol;
import org.ginger.im.storage.MessageStorageCoordinator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 业务 API 层：提供 HTTP 信令控制以及海量历史的极速读写操作
 *
 * @author ginger
 */
@RestController
@RequestMapping("/api/business")
public class IMMessageController {

    @Autowired(required = false)
    private JdbcTemplate jdbcTemplate;

    @Autowired(required = false)
    private MessageStorageCoordinator messageStorageCoordinator;

    /**
     * 快速写入 MySQL 数据库，用于存储热数据（最近聊天记录）
     */
    @PostMapping("/message/send")
    public Map<String, Object> sendMessage(@RequestBody IMProtocol message) {
        Map<String, Object> response = new HashMap<>();
        if (jdbcTemplate != null) {
            String sql = "INSERT INTO im_message_hot (sender_id, receiver_id, content, created_time) VALUES (?, ?, ?, NOW())";
            int rows = jdbcTemplate.update(sql, message.getSenderId(), message.getReceiverId(), message.getContent());
            response.put("success", rows > 0);
        } else {
            response.put("success", true);
        }
        
        // 协调进行冷热双通道分流存储（Redis高速会话缓存与Clickhouse大数据归档）
        if (messageStorageCoordinator != null) {
            messageStorageCoordinator.storeMessage(message);
        }

        response.put("message", "Message processed.");
        return response;
    }

    /**
     * 演示 Spring JDBC 对批量离线回执等数据的批量写入 (Batch Update)
     */
    @PostMapping("/message/batch-ack")
    public Map<String, Object> batchAck(@RequestBody List<String> messageIds) {
        Map<String, Object> response = new HashMap<>();
        if (jdbcTemplate != null) {
            String sql = "UPDATE im_message_hot SET status = 1 WHERE message_id = ?";
            int[] results = jdbcTemplate.batchUpdate(sql, new org.springframework.jdbc.core.BatchPreparedStatementSetter() {
                @Override
                public void setValues(java.sql.PreparedStatement ps, int i) throws java.sql.SQLException {
                    ps.setString(1, messageIds.get(i));
                }
                @Override
                public int getBatchSize() {
                    return messageIds.size();
                }
            });
            response.put("updatedRows", results.length);
        } else {
            response.put("updatedRows", messageIds.size());
        }

        response.put("success", true);
        return response;
    }

    /**
     * 将未送达/未确认 ACK 消息存入 Redis 离线表
     */
    @PostMapping("/message/offline/store")
    public Map<String, Object> storeOfflineMessage(@RequestBody IMProtocol message) {
        Map<String, Object> response = new HashMap<>();
        if (messageStorageCoordinator != null) {
            messageStorageCoordinator.storeOfflineMessage(message);
        }
        response.put("success", true);
        return response;
    }

    /**
     * 拉取指定用户的未读离线消息列表
     */
    @GetMapping("/message/offline/pull")
    public List<IMProtocol> pullOfflineMessages(@RequestParam String receiverId, @RequestParam(defaultValue = "0") long lastSeqId) {
        if (messageStorageCoordinator != null) {
            return messageStorageCoordinator.pullOfflineMessages(receiverId, lastSeqId);
        }
        return Collections.emptyList();
    }

    /**
     * 确认并清理已送达的离线消息
     */
    @PostMapping("/message/offline/ack")
    public Map<String, Object> ackOfflineMessages(@RequestParam String receiverId, @RequestParam long maxSeqId) {
        Map<String, Object> response = new HashMap<>();
        if (messageStorageCoordinator != null) {
            messageStorageCoordinator.ackOfflineMessages(receiverId, maxSeqId);
        }
        response.put("success", true);
        return response;
    }
}
