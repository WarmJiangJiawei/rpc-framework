package org.ginger.im.business.service;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.common.dto.KafkaMessagePayload;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.util.Date;
import java.util.List;

/**
 * 工业级 MySQL 16-散列分表 Sharding 服务 (海量消息扩容)
 *
 * @author ginger
 */
@Service
@Slf4j
public class MessageShardingService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(MessageShardingService.class);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RedisRecentMessageService recentMessageService;

    private static final int SHARD_COUNT = 16;

    @PostConstruct
    public void initShardedTables() {
        try {
            for (int i = 0; i < SHARD_COUNT; i++) {
                String tableName = "im_message_" + i;
                String sql = String.format("""
                    CREATE TABLE IF NOT EXISTS `%s` (
                      `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
                      `msg_id` VARCHAR(64) NOT NULL COMMENT '消息全局唯一 ID',
                      `chat_type` TINYINT NOT NULL DEFAULT 0 COMMENT '0-单聊, 1-群聊',
                      `sender_id` VARCHAR(64) NOT NULL COMMENT '发送方 ID',
                      `receiver_id` VARCHAR(64) NOT NULL COMMENT '接收方 ID',
                      `content` TEXT COMMENT '消息文本 Payload',
                      `msg_type` TINYINT NOT NULL DEFAULT 0 COMMENT '0-文本, 1-图片, 2-语音, 3-视频',
                      `media_url` VARCHAR(512) DEFAULT NULL COMMENT '媒体 URL',
                      `status` TINYINT NOT NULL DEFAULT 1 COMMENT '0-发送中, 1-已送达, 2-拒收, 3-撤回',
                      `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '消息创建时间',
                      PRIMARY KEY (`id`),
                      UNIQUE KEY `uk_msg_id` (`msg_id`),
                      KEY `idx_sender_receiver` (`sender_id`, `receiver_id`),
                      KEY `idx_create_time` (`create_time`)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """, tableName);
                jdbcTemplate.execute(sql);
            }
            log.info("工业级 MySQL 16 散列分表 (im_message_0 .. im_message_15) 初始化成功");
        } catch (Exception e) {
            log.warn("初始化分表降级: {}", e.getMessage());
        }
    }

    public String getPartitionTableName(Integer chatType, String senderId, String receiverId) {
        String sessionId = recentMessageService.buildSessionId(chatType, senderId, receiverId);
        int idx = Math.abs(sessionId.hashCode()) % SHARD_COUNT;
        return "im_message_" + idx;
    }

    /**
     * 将消息异步高效写入对应的 MySQL 散列分表
     */
    public void saveMessageToShard(KafkaMessagePayload payload) {
        try {
            String tableName = getPartitionTableName(payload.getChatType(), payload.getSenderId(), payload.getReceiverId());
            String sql = String.format("""
                INSERT INTO `%s` 
                (msg_id, chat_type, sender_id, receiver_id, content, msg_type, media_url, status, create_time)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE status = VALUES(status), content = VALUES(content);
            """, tableName);

            long ts = payload.getTimestamp() != null ? payload.getTimestamp() : System.currentTimeMillis();

            jdbcTemplate.update(sql,
                    payload.getMsgId(),
                    payload.getChatType() != null ? payload.getChatType() : 0,
                    payload.getSenderId(),
                    payload.getReceiverId(),
                    payload.getContent(),
                    payload.getMsgType() != null ? payload.getMsgType() : 0,
                    payload.getMediaUrl(),
                    1,
                    new Timestamp(ts)
            );

            log.debug("消息成功写入 MySQL 分表 [{}] -> [{}]", tableName, payload.getMsgId());
        } catch (Exception e) {
            log.error("分表写入异常: {}", e.getMessage());
        }
    }

    /**
     * 从对应的散列分表中全量精确查询历史消息记录（支持多表保底）
     */
    public List<KafkaMessagePayload> queryShardedHistoryMessages(Integer chatType, String senderId, String receiverId, int limit) {
        List<KafkaMessagePayload> result = new java.util.ArrayList<>();
        try {
            String tableName = getPartitionTableName(chatType, senderId, receiverId);
            String sql = String.format("""
                SELECT msg_id, chat_type, sender_id, receiver_id, content, msg_type, media_url, status, create_time 
                FROM `%s` 
                WHERE (sender_id = ? AND receiver_id = ?) OR (sender_id = ? AND receiver_id = ?) OR (receiver_id = ?)
                ORDER BY create_time ASC LIMIT %d
            """, tableName, limit);

            List<KafkaMessagePayload> list = jdbcTemplate.query(sql, (rs, rowNum) -> {
                Timestamp ts = rs.getTimestamp("create_time");
                return KafkaMessagePayload.builder()
                        .msgId(rs.getString("msg_id"))
                        .chatType(rs.getInt("chat_type"))
                        .senderId(rs.getString("sender_id"))
                        .receiverId(rs.getString("receiver_id"))
                        .content(rs.getString("content"))
                        .msgType(rs.getInt("msg_type"))
                        .mediaUrl(rs.getString("media_url"))
                        .timestamp(ts != null ? ts.getTime() : System.currentTimeMillis())
                        .build();
            }, senderId, receiverId, receiverId, senderId, receiverId);

            result.addAll(list);

            // 如果分表中尚无记录，从全局热表 im_message_hot 保底查询
            if (result.isEmpty()) {
                try {
                    String fallbackSql = "SELECT sender_id, receiver_id, content, created_time FROM im_message_hot WHERE (sender_id = ? AND receiver_id = ?) OR (sender_id = ? AND receiver_id = ?) OR (receiver_id = ?) ORDER BY created_time ASC LIMIT " + limit;
                    List<KafkaMessagePayload> fallbackList = jdbcTemplate.query(fallbackSql, (rs, rowNum) -> {
                        Timestamp ts = rs.getTimestamp("created_time");
                        return KafkaMessagePayload.builder()
                                .msgId(java.util.UUID.randomUUID().toString())
                                .chatType(chatType)
                                .senderId(rs.getString("sender_id"))
                                .receiverId(rs.getString("receiver_id"))
                                .content(rs.getString("content"))
                                .timestamp(ts != null ? ts.getTime() : System.currentTimeMillis())
                                .build();
                    }, senderId, receiverId, receiverId, senderId, receiverId);
                    result.addAll(fallbackList);
                } catch (Exception ex) {}
            }
        } catch (Exception e) {
            log.warn("分表历史消息查询降级: {}", e.getMessage());
        }
        return result;
    }
}
