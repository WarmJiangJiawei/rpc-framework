package org.ginger.im.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * IM 好友申请与验证记录表 JPA Entity
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "im_friend_apply")
public class FriendApplyEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "applicant_id", nullable = false, length = 64)
    private String applicantId;

    @Column(name = "target_id", nullable = false, length = 64)
    private String targetId;

    @Column(name = "greeting", length = 255)
    private String greeting;

    @Column(name = "status", nullable = false)
    private Integer status; // 0-待处理, 1-已同意, 2-已拒绝

    @Column(name = "reject_reason", length = 255)
    private String rejectReason;

    @Column(name = "create_time", insertable = false, updatable = false)
    private LocalDateTime createTime;
}
