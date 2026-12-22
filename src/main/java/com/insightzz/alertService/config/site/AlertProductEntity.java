package com.insightzz.alertService.config.site;

import jakarta.persistence.*;
import lombok.*;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/** One product (DATABASE.md 2.1). code = ProductType name. Schema: Flyway V2. */
@Entity
@Table(name = "alert_product")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AlertProductEntity {

    @Id
    @Column(length = 30)
    private String code;

    @Column(name = "display_name", length = 100, nullable = false)
    private String displayName;

    /** Null = the product sends no reminders (conveyor today). */
    @Column(name = "reminder_interval_minutes")
    private Integer reminderIntervalMinutes;

    /** Null = the product has no re-alert after skip (conveyor today). */
    @Column(name = "realert_after_skip_days")
    private Integer realertAfterSkipDays;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
