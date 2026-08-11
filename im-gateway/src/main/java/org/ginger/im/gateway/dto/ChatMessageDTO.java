package org.ginger.im.gateway.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.ginger.im.risk.annotation.RiskField;

/**
 * 聊天消息传输实体（DTO）
 * 用于风控字段映射提取与校验
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessageDTO {

    // 全局消息 ID
    private String msgId;

    // 单调递增 Sequence ID
    private long seqId;

    // 聊天类型: 0-单聊, 1-群聊
    private int chatType;

    // 群组 ID (当 chatType == 1 时有效)
    private String groupId;

    // 发送方 ID
    private String senderId;

    // 接收方 ID
    private String receiverId;

    // 标注风控核查的敏感字段
    @RiskField
    private String content;

    private java.util.List<String> atUserIds;
    private Integer isRecalled;
    private Integer isRead;
}

