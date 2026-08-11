package org.ginger.im.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 单张表情包图片 JPA Entity
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "im_sticker_item")
public class StickerItemEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pack_id", nullable = false)
    private Long packId;

    @Column(name = "title", length = 64)
    private String title;

    @Column(name = "img_url", nullable = false, length = 512)
    private String imgUrl;

    @Column(name = "sort_order")
    private Integer sortOrder;

    @Column(name = "create_time", insertable = false, updatable = false)
    private LocalDateTime createTime;
}
