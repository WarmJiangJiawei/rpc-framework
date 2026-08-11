package org.ginger.im.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 大厂标准 Kafka 异步消息总线传输 Payload DTO
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KafkaMessagePayload implements Serializable {

    private String msgId;
    private Integer chatType; // 0-单聊, 1-群聊
    private String senderId;
    private String receiverId;
    private String content;
    private Integer msgType; // 0-纯文本, 1-图片, 2-语音, 3-视频, 8-引用, 9-撤回
    private String mediaUrl;
    private Integer audioDuration;
    private String quoteMsgId;
    private String quoteContent;
    private Long timestamp;
}
