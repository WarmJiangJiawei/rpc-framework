package org.ginger.im.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 系统公告与安全风控广播通知 JPA Entity
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "im_system_notice")
public class SystemNoticeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "notice_id", nullable = false, length = 64, unique = true)
    private String noticeId;

    @Column(name = "user_id", length = 64)
    private String userId;

    @Column(name = "title", nullable = false, length = 128)
    private String title;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "notice_type", nullable = false)
    private Integer noticeType;

    @Column(name = "is_read", nullable = false)
    private Integer isRead;

    @Column(name = "create_time", insertable = false, updatable = false)
    private LocalDateTime createTime;
}
