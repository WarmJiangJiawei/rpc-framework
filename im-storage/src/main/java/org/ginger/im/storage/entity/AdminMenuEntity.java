package org.ginger.im.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.Date;

/**
 * 管理平台菜单与权限节点实体类 (表前缀: admin_)
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "admin_menu")
public class AdminMenuEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "parent_id")
    private Long parentId; // 0 表示根菜单

    @Column(name = "title", nullable = false, length = 50)
    private String title;

    @Column(name = "path", length = 100)
    private String path;

    @Column(name = "component", length = 100)
    private String component;

    @Column(name = "perm_code", length = 50)
    private String permCode;

    @Column(name = "menu_type")
    private Integer menuType; // 1-目录/菜单, 2-按钮/功能权限

    @Column(name = "sort_order")
    private Integer sortOrder;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "created_time")
    private Date createdTime;
}
