package org.ginger.im.common.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import org.ginger.im.common.protocol.Command;
import org.ginger.im.common.protocol.Packet;

/**
 * 群聊消息数据包
 *
 * @author ginger
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GroupChatMessage extends Packet {

    /**
     * 发送人用户 ID
     */
    private String fromUserId;

    /**
     * 接收群聊 ID
     */
    private String toGroupId;

    /**
     * 消息内容 (文本、表情标识、或语音 Base64)
     */
    private String message;

    /**
     * 消息类型: 0-文本, 1-表情/贴纸, 2-语音
     */
    private int msgType;

    @Override
    public byte getCommand() {
        return Command.GROUP_CHAT_MESSAGE;
    }
}
