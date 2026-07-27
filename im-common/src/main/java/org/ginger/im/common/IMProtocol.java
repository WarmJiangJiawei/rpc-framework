package org.ginger.im.common;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.io.Serializable;

/**
 * 统一的即时通讯传输控制载荷封装
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IMProtocol implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private byte command;      // 指令类型
    private String version;    // 协议版本
    private String msgId;      // 全局消息唯一标识
    private long seqId;        // 消息单调递增序列号
    private String senderId;   // 发送人
    private String receiverId; // 接收人/群组ID
    private int chatType;      // 0-单聊, 1-群聊
    private int msgType;       // 0-文本, 3-图片
    private String content;    // 消息载荷
    private long timestamp;    // 时间戳
}
