package org.ginger.im.common.constant;

/**
 * 工业级 Kafka 消息总线 Topic 与 Consumer Group 定义
 *
 * @author ginger
 */
public class ImKafkaTopics {

    /**
     * 实时聊天消息总线 Topic (单聊/群聊富媒体消息)
     */
    public static final String CHAT_MESSAGE_TOPIC = "im-message-topic";

    /**
     * 系统信令与状态变动 Topic (消息撤回/已读/踢下线)
     */
    public static final String SYSTEM_EVENT_TOPIC = "im-sys-event-topic";

    /**
     * 大厂标准消息持久化消费者组 ID
     */
    public static final String CONSUMER_GROUP_PERSISTENCE = "im-consumer-group-persistence";

    /**
     * 大厂标准 Redis 热数据缓存消费者组 ID
     */
    public static final String CONSUMER_GROUP_CACHE = "im-consumer-group-cache";
}
