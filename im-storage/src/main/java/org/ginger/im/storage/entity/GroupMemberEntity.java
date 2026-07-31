package org.ginger.im.storage.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.Date;

/**
 * 商业级群成员表 JPA Entity
 *
 * @author ginger
 */
@Entity
@Table(name = "im_group_member")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GroupMemberEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "group_id", nullable = false, length = 64)
    private String groupId;

    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(name = "role", nullable = false)
    private Integer role; // 0-普通成员, 1-管理员, 2-群主

    @Column(name = "join_time", nullable = false, updatable = false)
    @Temporal(TemporalType.TIMESTAMP)
    private Date joinTime;

    @PrePersist
    protected void onCreate() {
        if (joinTime == null) {
            joinTime = new Date();
        }
        if (role == null) {
            role = 0;
        }
    }
}
