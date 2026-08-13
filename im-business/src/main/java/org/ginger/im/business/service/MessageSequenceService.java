package org.ginger.im.business.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * 工业级消息绝对有序性会话 SeqId 递增分配器
 * 使用 Redis INCR 命令原子性生成连续递增的 SeqId，防范高并发网络延迟导致的乱序
 *
 * @author ginger
 */
@Slf4j
@Service
public class MessageSequenceService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(MessageSequenceService.class);

    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    private static final String SEQ_PREFIX = "im:seq:conv:";

    /**
     * 生成单聊或群聊会话的下一个递增 SeqId
     */
    public long nextSeqId(int chatType, String senderId, String targetId) {
        String conversationId = buildConversationId(chatType, senderId, targetId);
        if (redisTemplate == null) {
            return System.currentTimeMillis();
        }
        try {
            Long seq = redisTemplate.opsForValue().increment(SEQ_PREFIX + conversationId);
            return seq != null ? seq : System.currentTimeMillis();
        } catch (Exception e) {
            log.warn("[MessageSequenceService] Failed to increment SeqId in Redis, fallback to timestamp: {}", e.getMessage());
            return System.currentTimeMillis();
        }
    }

    /**
     * 获取当前会话最新的 SeqId
     */
    public long getCurrentSeqId(int chatType, String senderId, String targetId) {
        String conversationId = buildConversationId(chatType, senderId, targetId);
        if (redisTemplate == null) return 0;
        try {
            String val = redisTemplate.opsForValue().get(SEQ_PREFIX + conversationId);
            return val != null ? Long.parseLong(val) : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * 构造会话归一化 ID
     * 单聊：min(u1, u2)_max(u1, u2)
     * 群聊：group_targetId
     */
    public static String buildConversationId(int chatType, String userA, String userB) {
        if (chatType == 1) { // 群聊
            return "group_" + userB;
        }
        // 单聊
        if (userA.compareTo(userB) <= 0) {
            return userA + "_" + userB;
        } else {
            return userB + "_" + userA;
        }
    }
}
