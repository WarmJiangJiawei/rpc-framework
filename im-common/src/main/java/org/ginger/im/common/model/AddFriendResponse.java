package org.ginger.im.common.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import org.ginger.im.common.protocol.Command;
import org.ginger.im.common.protocol.Packet;

import java.util.Set;

/**
 * 添加好友响应包
 *
 * @author ginger
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AddFriendResponse extends Packet {

    private boolean success;
    private String message;
    private String friendId;
    /**
     * 最新好友列表 (用于客户端页面实时更新)
     */
    private Set<String> friends;

    @Override
    public byte getCommand() {
        return Command.ADD_FRIEND_RESPONSE;
    }
}
