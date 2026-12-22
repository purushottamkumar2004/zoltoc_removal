package com.insightzz.alertService.config.site;

import jakarta.persistence.*;
import lombok.*;

import com.fasterxml.jackson.databind.JsonNode;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Template of a product and kind; siteId null = product default, set = override for that site
 * (DATABASE.md 2.4). Schema: Flyway V2, whose generated column site_scope is not mapped here.
 */
@Entity
@Table(name = "whatsapp_template")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WhatsAppTemplateEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_code", length = 30, nullable = false)
    private String productCode;

    /** NEW_ALERT, REMINDER, REALERT_AFTER_SKIP. */
    @Column(name = "kind", length = 40, nullable = false)
    private String kind;

    @Column(name = "template_name", length = 512, nullable = false)
    private String templateName;

    @Builder.Default
    @Column(nullable = false, length = 15)
    private String language = "en";

    /** Array of alert fields for {{1}}, {{2}}, ... Stored only; MetaMessages still fills the template (F19a). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "param_mapping")
    private JsonNode paramMapping;

    @Column(name = "site_id")
    private Long siteId;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;
}
