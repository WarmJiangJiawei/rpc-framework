package org.ginger.im.common.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import org.ginger.im.common.protocol.Command;
import org.ginger.im.common.protocol.Packet;

/**
 * 好友在线状态（上线/下线）变更实时通知数据包
 *
 * @author ginger
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FriendStatusNotification extends Packet {

    /**
     * 变更状态的用户 ID
     */
    private String userId;

    /**
     * 是否在线: true-上线, false-下线
     */
    private boolean online;

    @Override
    public byte getCommand() {
        return Command.FRIEND_STATUS_NOTIFICATION;
    }
}
