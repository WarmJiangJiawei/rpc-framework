package org.ginger.im.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 工业级 Groovy 动态风控规则 JPA Entity
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "im_groovy_rule")
public class GroovyRuleEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rule_key", nullable = false, unique = true, length = 64)
    private String ruleKey;

    @Column(name = "rule_name", nullable = false, length = 64)
    private String ruleName;

    @Column(name = "description", length = 255)
    private String description;

    @Lob
    @Column(name = "script_content", columnDefinition = "TEXT", nullable = false)
    private String scriptContent;

    @Column(name = "version", length = 32)
    private String version; // 例如: v1.0, v1.1

    @Column(name = "action_type", length = 32)
    private String actionType; // REJECT (强行阻断), WARN (警告), SILENT_DROP (静默丢弃), REVIEW (转人工审计)

    @Column(name = "priority")
    private Integer priority; // 执行优先级，数字越小优先级越高

    @Column(name = "hit_count")
    private Long hitCount; // 规则累计命中触发次数

    @Column(name = "status")
    private Integer status; // 1-已启用, 0-已停用

    @Column(name = "create_time", insertable = false, updatable = false)
    private LocalDateTime createTime;

    @Column(name = "update_time", insertable = false, updatable = false)
    private LocalDateTime updateTime;
}
