package org.ginger.im.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.Date;

/**
 * IM 核心消息日志 JPA Entity 实体 (映射 im_message_hot 表)
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "im_message_hot")
public class MessageEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "msg_id", length = 64)
    private String msgId;

    @Column(name = "seq_id")
    private Long seqId;

    @Column(name = "sender_id", nullable = false, length = 64)
    private String senderId;

    @Column(name = "receiver_id", nullable = false, length = 64)
    private String receiverId;

    @Column(name = "content", columnDefinition = "TEXT")
    private String content;

    @Column(name = "chat_type")
    private Integer chatType; // 0-单聊, 1-群聊

    @Column(name = "msg_type")
    private Integer msgType; // 0-文本, 1-表情, 2-语音, 99-系统通知

    @Column(name = "status")
    private Integer status; // 0-发送中, 1-已送达, 2-已读/已拦截

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "created_time")
    private Date createdTime;
}
