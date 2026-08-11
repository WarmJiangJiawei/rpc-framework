package org.ginger.im.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 特定用户专属表情包授权关联 JPA Entity
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "im_user_sticker_pack")
public class UserStickerPackEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(name = "pack_id", nullable = false)
    private Long packId;

    @Column(name = "create_time", insertable = false, updatable = false)
    private LocalDateTime createTime;
}
