package org.ginger.im.common.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import org.ginger.im.common.protocol.Command;
import org.ginger.im.common.protocol.Packet;

import java.util.List;

/**
 * 创建群聊响应包
 *
 * @author ginger
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateGroupResponse extends Packet {

    private boolean success;
    private String message;
    private String groupId;
    private String groupName;
    private List<String> memberIds;

    @Override
    public byte getCommand() {
        return Command.CREATE_GROUP_RESPONSE;
    }
}
