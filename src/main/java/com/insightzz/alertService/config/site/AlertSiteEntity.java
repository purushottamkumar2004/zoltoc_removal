package com.insightzz.alertService.config.site;

import jakarta.persistence.*;
import lombok.*;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * One site of a product (DATABASE.md 2.2). Schema: Flyway V2.
 * <p>
 * Foreign keys are plain id columns in all entities of this package, so ddl-auto=update never touches the
 * keys that Flyway made.
 */
@Entity
@Table(name = "alert_site")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AlertSiteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_code", length = 30, nullable = false)
    private String productCode;

    /** What the plant sends as location, e.g. UTCL-Baga. */
    @Column(name = "site_code", length = 100, nullable = false)
    private String siteCode;

    @Column(name = "display_name", length = 150)
    private String displayName;

    /** META or ZOTOC; text, so an unknown value is a logged fallback and not a failed read. */
    @Column(name = "provider", length = 10, nullable = false)
    private String provider;

    /** Null = the default whatsapp_account. */
    @Column(name = "whatsapp_account_id")
    private Long whatsappAccountId;

    /** ACTIVE, PAUSED or DISABLED. */
    @Builder.Default
    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    @Column(name = "last_poll_at")
    private LocalDateTime lastPollAt;

    @Version
    @Column(nullable = false)
    private int version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "updated_by", length = 100)
    private String updatedBy;
}
