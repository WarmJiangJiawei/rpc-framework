package org.ginger.im.business.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.business.service.MessageShardingService;
import org.ginger.im.business.service.RedisRecentMessageService;
import org.ginger.im.common.constant.ImKafkaTopics;
import org.ginger.im.common.dto.KafkaMessagePayload;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * 工业级 Kafka 消息总线 异步高并发 Consumer 监听器
 * 负责消费 Kafka 消息，并行写入 Redis ZSet 0ms 热缓存及 MySQL 16 散列分表
 *
 * @author ginger
 */
@Component
@Slf4j
public class ImMessageKafkaConsumer {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ImMessageKafkaConsumer.class);

    @Autowired
    private RedisRecentMessageService recentMessageService;

    @Autowired
    private MessageShardingService shardingService;

    @Autowired(required = false)
    private org.ginger.im.storage.ClickhouseChatStorage clickhouseChatStorage;

    private final ObjectMapper mapper = new ObjectMapper();

    @KafkaListener(topics = ImKafkaTopics.CHAT_MESSAGE_TOPIC, groupId = ImKafkaTopics.CONSUMER_GROUP_PERSISTENCE)
    public void onChatMessageReceived(String jsonPayload) {
        try {
            KafkaMessagePayload payload = mapper.readValue(jsonPayload, KafkaMessagePayload.class);
            log.info("Kafka 消费端接收消息 [{}] 从频道 [{}]: {}", payload.getMsgId(), payload.getSenderId(), payload.getContent());

            // 1. 存入 Redis ZSet 热缓存 (0ms 离线快速拉取)
            recentMessageService.pushRecentMessage(payload);

            // 2. 异步落盘至对应的 MySQL 散列分表 (im_message_0 .. im_message_15)
            shardingService.saveMessageToShard(payload);

            // 3. 异步平滑投递至 ClickHouse 海量冷数据归档池 (3s/1000条批量自动刷盘)
            if (clickhouseChatStorage != null) {
                clickhouseChatStorage.asyncStoreMessage(payload);
            }

        } catch (Exception e) {
            log.error("Kafka 消息消费失败: {}", e.getMessage(), e);
        }
    }
}
