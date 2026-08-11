package org.ginger.im.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 表情包专辑 JPA Entity
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "im_sticker_pack")
public class StickerPackEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pack_key", nullable = false, unique = true, length = 64)
    private String packKey;

    @Column(name = "pack_name", nullable = false, length = 64)
    private String packName;

    @Column(name = "cover_url", length = 512)
    private String coverUrl;

    @Column(name = "pack_type", nullable = false)
    private Integer packType; // 0-全员通用, 1-特定用户专属

    @Column(name = "status")
    private Integer status; // 1-启用, 0-停用

    @Column(name = "sort_order")
    private Integer sortOrder;

    @Column(name = "create_time", insertable = false, updatable = false)
    private LocalDateTime createTime;
}
