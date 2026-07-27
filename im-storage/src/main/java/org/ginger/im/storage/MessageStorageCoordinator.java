package org.ginger.im.storage;

import org.ginger.im.common.IMProtocol;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 消息持久化冷热存储门面协调器
 * 负责分发消息到 Redis 高速缓存层（热通道）及 ClickHouse 冷归档持久层（冷通道）
 *
 * @author ginger
 */
@Service
public class MessageStorageCoordinator {

    @Autowired
    private RedisChatStorage redisChatStorage;

    @Autowired
    private ClickhouseChatStorage clickhouseChatStorage;

    /**
     * 统一处理消息的冷热双通道分流存储
     */
    public void storeMessage(IMProtocol msg) {
        if (msg == null) {
            return;
        }
        
        // 1. 推送至 Redis 进行热会话最近消息的高速缓存（热数据，满足秒级低延迟的近期会话查询）
        redisChatStorage.cacheRecentMessage(msg);

        // 2. 异步投递至 ClickHouse 工作线程池进行海量大数据的冷归档持久化（冷数据，满足长期历史检索与数据风控审计）
        clickhouseChatStorage.asyncStoreMessage(msg);
    }

    public void storeOfflineMessage(IMProtocol msg) {
        if (redisChatStorage != null) {
            redisChatStorage.storeOfflineMessage(msg);
        }
    }

    public java.util.List<IMProtocol> pullOfflineMessages(String receiverId, long lastSeqId) {
        if (redisChatStorage != null) {
            return redisChatStorage.pullOfflineMessages(receiverId, lastSeqId);
        }
        return java.util.Collections.emptyList();
    }

    public void ackOfflineMessages(String receiverId, long maxSeqId) {
        if (redisChatStorage != null) {
            redisChatStorage.ackOfflineMessages(receiverId, maxSeqId);
        }
    }
}
