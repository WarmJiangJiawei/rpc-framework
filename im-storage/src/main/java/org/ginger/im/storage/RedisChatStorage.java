package org.ginger.im.storage;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.common.IMProtocol;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * Redis 热数据缓存仓
 * 提供秒级低延迟的最近聊天会话与历史消息高速缓存
 *
 * @author ginger
 */
@Slf4j
@Service
public class RedisChatStorage {

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 将合规消息缓存至 Redis 会话列表中（仅保留最近 100 条热数据）
     */
    public void cacheRecentMessage(IMProtocol msg) {
        if (msg == null || msg.getSenderId() == null || msg.getReceiverId() == null) {
            return;
        }

        try {
            // 1. 构建唯一的会话 Key（将 ID 字典序升序排序，保证单聊双方读写同一会话）
            String userKeyPart;
            if (msg.getChatType() == 1) {
                // 群聊会话以群 ID 唯一标识
                userKeyPart = "group:" + msg.getReceiverId();
            } else {
                // 单聊会话：对 sender 和 receiver 排序组合
                String u1 = msg.getSenderId();
                String u2 = msg.getReceiverId();
                userKeyPart = u1.compareTo(u2) < 0 ? u1 + "_" + u2 : u2 + "_" + u1;
            }
            
            String redisKey = "im:chat:recent:" + userKeyPart;
            String jsonVal = MAPPER.writeValueAsString(msg);

            // 2. 右侧推送最新聊天记录
            stringRedisTemplate.opsForList().rightPush(redisKey, jsonVal);

            // 3. 限制列表长度，仅保留最近 100 条做缓存
            stringRedisTemplate.opsForList().trim(redisKey, -100, -1);

            // 4. 设置过期时间（例如 7 天），过期后自动清理非活跃会话
            stringRedisTemplate.expire(redisKey, 7, TimeUnit.DAYS);

            log.info("Cached message to Redis list [{}]: {} -> {}", redisKey, msg.getSenderId(), msg.getReceiverId());
        } catch (Exception e) {
            log.error("Failed to cache message to Redis", e);
        }
    }

    /**
     * 将未送达/未收到 ACK 的消息写入 Redis 离线 ZSET 队列
     */
    public void storeOfflineMessage(IMProtocol msg) {
        if (msg == null || msg.getReceiverId() == null) {
            return;
        }

        try {
            String redisKey = "im:offline:" + msg.getReceiverId();
            String jsonVal = MAPPER.writeValueAsString(msg);
            double score = msg.getSeqId() > 0 ? (double) msg.getSeqId() : (double) System.currentTimeMillis();

            // 使用 ZSET 按照 seqId (score) 保持消息严格有序
            stringRedisTemplate.opsForZSet().add(redisKey, jsonVal, score);
            stringRedisTemplate.expire(redisKey, 30, TimeUnit.DAYS);

            log.info("Stored offline message to Redis ZSET [{}] with seqId={}: {} -> {}", 
                    redisKey, msg.getSeqId(), msg.getSenderId(), msg.getReceiverId());
        } catch (Exception e) {
            log.error("Failed to store offline message to Redis", e);
        }
    }

    /**
     * 拉取客户端未读的离线消息列表 (大于 lastSeqId)
     */
    public java.util.List<IMProtocol> pullOfflineMessages(String receiverId, long lastSeqId) {
        java.util.List<IMProtocol> list = new java.util.ArrayList<>();
        if (receiverId == null || stringRedisTemplate == null) {
            return list;
        }

        try {
            String redisKey = "im:offline:" + receiverId;
            java.util.Set<String> set = stringRedisTemplate.opsForZSet().rangeByScore(redisKey, lastSeqId + 1, Double.MAX_VALUE);
            if (set != null && !set.isEmpty()) {
                for (String json : set) {
                    IMProtocol protocol = MAPPER.readValue(json, IMProtocol.class);
                    list.add(protocol);
                }
            }
            log.info("Pulled {} offline messages for receiver [{}] (lastSeqId={})", list.size(), receiverId, lastSeqId);
        } catch (Exception e) {
            log.error("Failed to pull offline messages for receiver [{}]", receiverId, e);
        }
        return list;
    }

    /**
     * 确认并清理已成功消费的离线消息 (<= maxSeqId)
     */
    public void ackOfflineMessages(String receiverId, long maxSeqId) {
        if (receiverId == null || stringRedisTemplate == null) {
            return;
        }

        try {
            String redisKey = "im:offline:" + receiverId;
            stringRedisTemplate.opsForZSet().removeRangeByScore(redisKey, 0, maxSeqId);
            log.info("Acked and purged offline messages for [{}] up to seqId {}", receiverId, maxSeqId);
        } catch (Exception e) {
            log.error("Failed to ack offline messages for [{}]", receiverId, e);
        }
    }
}
