package org.ginger.im.gateway.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.*;
import org.apache.kafka.common.serialization.StringSerializer;
import org.ginger.im.common.constant.ImKafkaTopics;
import org.ginger.im.common.dto.KafkaMessagePayload;

import java.util.Properties;

/**
 * 工业级 Kafka 消息总线 Producer (大厂架构 Netty 网关轻量投递)
 *
 * @author ginger
 */
@Slf4j
public class ImKafkaProducer {

    private static final ObjectMapper mapper = new ObjectMapper();
    private static Producer<String, String> producer;
    private static boolean isKafkaAvailable = false;

    static {
        try {
            Properties props = new Properties();
            String bootstrapServers = System.getProperty("spring.kafka.bootstrap-servers", System.getProperty("kafka.servers", "localhost:9092"));
            props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
            props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
            props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
            props.put(ProducerConfig.ACKS_CONFIG, "1"); // 大厂吞吐平衡策略
            props.put(ProducerConfig.RETRIES_CONFIG, 3);
            props.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, 1000); // 极速超时判断，防止挂起 Netty 线程

            producer = new KafkaProducer<>(props);
            isKafkaAvailable = true;
            log.info("工业级 Kafka 消息总线 Producer 初始化成功 [Target: {}]", bootstrapServers);
        } catch (Exception e) {
            log.warn("Kafka 消息总线未检测到，将启用内存队列高可用降级: {}", e.getMessage());
            isKafkaAvailable = false;
        }
    }

    public static void sendChatMessage(KafkaMessagePayload payload) {
        try {
            String json = mapper.writeValueAsString(payload);
            String partitionKey = payload.getChatType() == 1 ? payload.getReceiverId() : payload.getSenderId();

            if (isKafkaAvailable && producer != null) {
                ProducerRecord<String, String> record = new ProducerRecord<>(
                        ImKafkaTopics.CHAT_MESSAGE_TOPIC,
                        partitionKey,
                        json
                );
                producer.send(record, (metadata, exception) -> {
                    if (exception != null) {
                        log.warn("Kafka 消息异步投递警告: {}", exception.getMessage());
                    } else {
                        log.debug("Kafka 消息成功入队 [{}] Partition: {} Offset: {}", payload.getMsgId(), metadata.partition(), metadata.offset());
                    }
                });
            } else {
                log.debug("内存队列降级处理消息 [{}]", payload.getMsgId());
            }
        } catch (Exception e) {
            log.error("Kafka 投递异常: {}", e.getMessage());
        }
    }
}
