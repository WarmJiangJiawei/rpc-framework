package org.ginger.im.business.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.common.dto.KafkaMessagePayload;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 工业级 Redis 8.0 ZSet 最近消息热数据缓存服务 (0ms 极速加载)
 *
 * @author ginger
 */
@Service
@Slf4j
public class RedisRecentMessageService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(RedisRecentMessageService.class);

    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    private final ObjectMapper mapper = new ObjectMapper();

    private static final String REDIS_KEY_PREFIX = "IM:CHAT:RECENT:";
    private static final int MAX_RECENT_COUNT = 100; // 每个会话保留最近 100 条热数据

    public String buildSessionId(Integer chatType, String id1, String id2) {
        if (chatType == 1) {
            return id2; // 群聊 SessionId 为 groupId
        }
        // 单聊 SessionId 按字典序排序，保证双方共享同一 SessionKey
        return id1.compareTo(id2) < 0 ? id1 + "_" + id2 : id2 + "_" + id1;
    }

    /**
     * 将新消息存入 Redis ZSet 热数据缓存
     */
    public void pushRecentMessage(KafkaMessagePayload payload) {
        if (redisTemplate == null) return;

        try {
            String sessionId = buildSessionId(payload.getChatType(), payload.getSenderId(), payload.getReceiverId());
            String redisKey = REDIS_KEY_PREFIX + sessionId;
            String jsonStr = mapper.writeValueAsString(payload);
            double score = payload.getTimestamp() != null ? payload.getTimestamp().doubleValue() : System.currentTimeMillis();

            redisTemplate.opsForZSet().add(redisKey, jsonStr, score);

            // 保持最近 100 条热数据，修剪超长历史
            Long card = redisTemplate.opsForZSet().zCard(redisKey);
            if (card != null && card > MAX_RECENT_COUNT) {
                redisTemplate.opsForZSet().removeRange(redisKey, 0, card - MAX_RECENT_COUNT - 1);
            }

            log.debug("Redis ZSet 热消息缓存写入成功 [{}] Session: {}", payload.getMsgId(), sessionId);
        } catch (Exception e) {
            log.warn("Redis ZSet 热缓存写入降级: {}", e.getMessage());
        }
    }

    /**
     * 从 Redis ZSet 中极速拉取最近 N 条热数据消息
     */
    public List<KafkaMessagePayload> getRecentHotMessages(Integer chatType, String id1, String id2, int limit) {
        if (redisTemplate == null) return Collections.emptyList();

        try {
            String sessionId = buildSessionId(chatType, id1, id2);
            String redisKey = REDIS_KEY_PREFIX + sessionId;

            Set<String> jsonSet = redisTemplate.opsForZSet().reverseRange(redisKey, 0, limit - 1);
            if (jsonSet == null || jsonSet.isEmpty()) {
                return Collections.emptyList();
            }

            List<KafkaMessagePayload> list = new ArrayList<>();
            for (String json : jsonSet) {
                try {
                    KafkaMessagePayload payload = mapper.readValue(json, KafkaMessagePayload.class);
                    list.add(payload);
                } catch (Exception ex) {}
            }

            // 按时间戳升序返回
            list.sort(Comparator.comparingLong(p -> p.getTimestamp() != null ? p.getTimestamp() : 0L));
            return list;
        } catch (Exception e) {
            log.warn("拉取 Redis 热消息降级: {}", e.getMessage());
            return Collections.emptyList();
        }
    }
}
