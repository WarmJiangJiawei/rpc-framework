package org.ginger.im.storage.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.Date;

/**
 * 商业级群组主表 JPA Entity
 *
 * @author ginger
 */
@Entity
@Table(name = "im_group")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GroupEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "group_id", nullable = false, unique = true, length = 64)
    private String groupId;

    @Column(name = "group_name", nullable = false, length = 128)
    private String groupName;

    @Column(name = "avatar", length = 255)
    private String avatar;

    @Column(name = "owner_id", nullable = false, length = 64)
    private String ownerId;

    @Column(name = "announcement", columnDefinition = "TEXT")
    private String announcement;

    @Column(name = "is_muted")
    private Integer isMuted; // 0-正常, 1-全员禁言

    @Column(name = "ai_summary_threshold")
    private Integer aiSummaryThreshold; // AI 摘要触发门槛，默认 50 条

    @Column(name = "create_time", nullable = false, updatable = false)
    @Temporal(TemporalType.TIMESTAMP)
    private Date createTime;

    @PrePersist
    protected void onCreate() {
        if (createTime == null) {
            createTime = new Date();
        }
    }
}
