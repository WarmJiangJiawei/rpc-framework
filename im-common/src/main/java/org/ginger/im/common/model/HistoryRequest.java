package org.ginger.im.common.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.ginger.im.common.protocol.Command;
import org.ginger.im.common.protocol.Packet;

/**
 * 历史记录拉取请求
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HistoryRequest extends Packet {
    private String userId;
    private String targetId; // 好友 ID 或群组 ID
    private int chatType;    // 0: 私聊, 1: 群聊

    @Override
    public byte getCommand() {
        return Command.HISTORY_REQUEST;
    }
}
