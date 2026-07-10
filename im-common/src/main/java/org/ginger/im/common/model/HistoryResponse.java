package org.ginger.im.common.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.ginger.im.common.protocol.Command;
import org.ginger.im.common.protocol.Packet;

import java.io.Serializable;
import java.util.List;

/**
 * 历史记录拉取响应
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HistoryResponse extends Packet {
    private String targetId;
    private int chatType; // 0: 私聊, 1: 群聊
    private List<HistoryMessageInfo> messages;

    @Override
    public byte getCommand() {
        return Command.HISTORY_RESPONSE;
    }

    /**
     * 历史记录单条数据模型 (避免 JSON 反序列化多态问题)
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HistoryMessageInfo implements Serializable {
        private String fromUserId;
        private String toId; // 接收方 ID（好友 ID 或群组 ID）
        private String message;
        private int msgType; // 0: 文本, 1: 表情, 2: 语音
        private long createdTime; // 时间戳
    }
}
