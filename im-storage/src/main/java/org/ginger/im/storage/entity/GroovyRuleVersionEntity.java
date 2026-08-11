package org.ginger.im.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Groovy 规则版本快照历史表 (支持一键回滚与变更审计)
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "im_groovy_rule_version")
public class GroovyRuleVersionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rule_key", nullable = false, length = 64)
    private String ruleKey;

    @Column(name = "version", nullable = false, length = 32)
    private String version;

    @Column(name = "operator", length = 64)
    private String operator; // 操作管理员

    @Lob
    @Column(name = "script_content", columnDefinition = "TEXT", nullable = false)
    private String scriptContent;

    @Column(name = "change_log", length = 255)
    private String changeLog;

    @Column(name = "created_time", insertable = false, updatable = false)
    private LocalDateTime createdTime;
}
