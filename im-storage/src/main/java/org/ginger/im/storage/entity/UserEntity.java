package org.ginger.im.storage.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.time.LocalDateTime;

/**
 * IM 核心用户表 JPA Entity 实体
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "im_user")
public class UserEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true, length = 64)
    private String userId;

    @Column(name = "nickname", length = 64)
    private String nickname;

    @Column(name = "avatar", length = 255)
    private String avatar;

    @Column(name = "password", nullable = false, length = 128)
    private String password;

    @Column(name = "salt", nullable = false, length = 32)
    private String salt;

    @Column(name = "status")
    private Integer status;

    @Column(name = "signature", length = 255)
    private String signature;

    @Column(name = "gender")
    private Integer gender; // 0-未知, 1-男, 2-女

    @Column(name = "create_time")
    private LocalDateTime createTime;

    @Column(name = "update_time")
    private LocalDateTime updateTime;

    @PrePersist
    public void prePersist() {
        if (createTime == null) {
            createTime = LocalDateTime.now();
        }
        if (updateTime == null) {
            updateTime = LocalDateTime.now();
        }
    }

    @PreUpdate
    public void preUpdate() {
        updateTime = LocalDateTime.now();
    }
}
