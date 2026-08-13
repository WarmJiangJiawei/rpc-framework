package org.ginger.im.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 用户偏好与系统设置 JPA Entity
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "im_user_settings")
public class UserSettingsEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, length = 64, unique = true)
    private String userId;

    @Column(name = "sound_enabled", nullable = false)
    private Integer soundEnabled;

    @Column(name = "vibrate_enabled", nullable = false)
    private Integer vibrateEnabled;

    @Column(name = "push_preview", nullable = false)
    private Integer pushPreview;

    @Column(name = "theme_mode", nullable = false)
    private Integer themeMode;

    @Column(name = "update_time", insertable = false, updatable = false)
    private LocalDateTime updateTime;
}
