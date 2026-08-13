package org.ginger.im.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "im_conversation")
public class ConversationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(name = "peer_id", nullable = false, length = 64)
    private String peerId;

    @Column(name = "chat_type", nullable = false)
    private Integer chatType; // 0-单聊, 1-群聊

    @Column(name = "last_msg_id", length = 64)
    private String lastMsgId;

    @Column(name = "last_msg_content", length = 512)
    private String lastMsgContent;

    @Column(name = "last_msg_time")
    private Date lastMsgTime;

    @Column(name = "unread_count", nullable = false)
    private Integer unreadCount;

    @Column(name = "has_at", nullable = false)
    private Integer hasAt; // 0-无, 1-有

    @Column(name = "is_top", nullable = false)
    private Integer isTop; // 0-否, 1-是

    @Column(name = "is_mute", nullable = false)
    private Integer isMute; // 0-否, 1-是

    @Column(name = "update_time", insertable = false, updatable = false)
    private Date updateTime;
}
