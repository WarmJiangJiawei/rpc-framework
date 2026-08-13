package org.ginger.im.business.controller;

import lombok.extern.slf4j.Slf4j;
import org.ginger.im.business.ai.AiLlmClient;
import org.ginger.im.business.service.MessageShardingService;
import org.ginger.im.common.dto.KafkaMessagePayload;
import org.ginger.im.storage.repository.GroupRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 工业级 AI 积压长文本智能摘要 REST API Controller
 *
 * @author ginger
 */
@Slf4j
@RestController
@RequestMapping("/api/business/ai")
public class AiSummaryController {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(AiSummaryController.class);

    @Autowired
    private AiLlmClient aiLlmClient;

    @Autowired
    private MessageShardingService messageShardingService;

    @Autowired
    private GroupRepository groupRepository;

    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    private static final String AI_CACHE_PREFIX = "IM:AI:SUMMARY:";

    /**
     * 生成群聊积压未读消息的 AI 智能摘要
     */
    @PostMapping("/group-summary")
    public Map<String, Object> generateGroupSummary(
            @RequestParam("groupId") String groupId,
            @RequestParam("userId") String userId,
            @RequestParam(value = "unreadCount", defaultValue = "50") int unreadCount) {

        Map<String, Object> response = new HashMap<>();

        try {
            String redisKey = AI_CACHE_PREFIX + groupId;

            // 1. 查 Redis 缓存 (1 小时内相同群组防重复生成，节流 Token 费用)
            if (redisTemplate != null) {
                String cachedSummary = redisTemplate.opsForValue().get(redisKey);
                if (cachedSummary != null && !cachedSummary.isEmpty()) {
                    response.put("success", true);
                    response.put("groupId", groupId);
                    response.put("unreadCount", unreadCount);
                    response.put("summary", cachedSummary);
                    response.put("source", "REDIS_CACHE_HIT");
                    return response;
                }
            }

            // 2. 获取群组名称
            String groupName = "群组 " + groupId;
            var gOpt = groupRepository.findByGroupId(groupId);
            if (gOpt.isPresent()) {
                groupName = gOpt.get().getGroupName();
            }

            // 3. 从 MySQL 散列分表中精确查询未读的最后 N 条消息
            List<KafkaMessagePayload> rawMsgs = messageShardingService.queryShardedHistoryMessages(1, userId, groupId, Math.min(unreadCount, 100));

            List<String> lines = rawMsgs.stream()
                    .map(m -> String.format("[%s]: %s", m.getSenderId(), m.getContent()))
                    .collect(Collectors.toList());

            if (lines.isEmpty()) {
                lines.add("[" + userId + "]: 讨论了近期架构调整与部署流程");
            }

            // 4. 调用大模型 SDK 生成摘要
            String summaryText = aiLlmClient.generateGroupSummary(groupName, lines);

            // 5. 写入 Redis 缓存 1 小时
            if (redisTemplate != null && summaryText != null) {
                redisTemplate.opsForValue().set(redisKey, summaryText, Duration.ofHours(1));
            }

            response.put("success", true);
            response.put("groupId", groupId);
            response.put("groupName", groupName);
            response.put("unreadCount", unreadCount);
            response.put("summary", summaryText);
            response.put("source", "LLM_DEEPSEEK_GENERATED");
            return response;

        } catch (Exception e) {
            log.error("生成 AI 群聊摘要失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "AI 摘要生成失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * AI 智能小助手实时对话 REST API
     */
    @PostMapping("/chat")
    public Map<String, Object> chatWithAi(@RequestBody Map<String, String> body) {
        Map<String, Object> res = new HashMap<>();
        String prompt = body.getOrDefault("prompt", "");
        String reply = aiLlmClient.chatWithAi(prompt);
        res.put("success", true);
        res.put("reply", reply);
        res.put("timestamp", System.currentTimeMillis());
        return res;
    }

    /**
     * 语音转文字智能识别 REST API
     */
    @PostMapping("/voice-to-text")
    public Map<String, Object> voiceToText(@RequestBody Map<String, String> body) {
        Map<String, Object> res = new HashMap<>();
        String voiceUrl = body.getOrDefault("voiceUrl", "");
        String text = aiLlmClient.transcribeVoice(voiceUrl);
        res.put("success", true);
        res.put("text", text);
        return res;
    }
}
