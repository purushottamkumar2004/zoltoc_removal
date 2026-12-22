package com.insightzz.alertService.config.site;

import jakarta.persistence.*;
import lombok.*;

import com.fasterxml.jackson.databind.JsonNode;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/** One change of the site configuration (DATABASE.md 2.6). Written from F19b on. Schema: Flyway V2. */
@Entity
@Table(name = "config_audit")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConfigAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "entity", length = 50, nullable = false)
    private String entity;

    /** Text: alert_product has a code as key, the other tables a number. */
    @Column(name = "entity_id", length = 100, nullable = false)
    private String entityId;

    /** CREATE, UPDATE or DISABLE. */
    @Column(name = "action", length = 20, nullable = false)
    private String action;

    @Column(name = "changed_by", length = 100)
    private String changedBy;

    @CreationTimestamp
    @Column(name = "changed_at", nullable = false, updatable = false)
    private LocalDateTime changedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "before_json")
    private JsonNode beforeJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "after_json")
    private JsonNode afterJson;
}
