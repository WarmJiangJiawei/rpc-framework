package org.ginger.im.common.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import org.ginger.im.common.protocol.Command;
import org.ginger.im.common.protocol.Packet;

/**
 * 单聊消息数据包
 *
 * @author ginger
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessage extends Packet {

    /**
     * 发送人用户 ID
     */
    private String fromUserId;

    /**
     * 接收人用户 ID
     */
    private String toUserId;

    /**
     * 聊天消息明文内容
     */
    private String message;

    /**
     * 消息类型: 0-文本, 1-表情/贴纸, 2-语音
     */
    private int msgType;

    @Override
    public byte getCommand() {
        return Command.CHAT_MESSAGE;
    }
}
