package com.insightzz.alertService.config.site;

import jakarta.persistence.*;
import lombok.*;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/** Which contact serves which site, and what they receive (DATABASE.md 2.3). Schema: Flyway V2. */
@Entity
@Table(name = "alert_site_contact")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AlertSiteContactEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "site_id", nullable = false)
    private Long siteId;

    @Column(name = "contact_id", nullable = false)
    private Long contactId;

    /** OPERATOR, SUPERVISOR or ESCALATION. */
    @Builder.Default
    @Column(nullable = false, length = 20)
    private String role = "OPERATOR";

    @Builder.Default
    @Column(name = "receives_alerts", nullable = false)
    private boolean receivesAlerts = true;

    @Builder.Default
    @Column(name = "receives_reminders", nullable = false)
    private boolean receivesReminders = true;

    @Builder.Default
    @Column(name = "can_act", nullable = false)
    private boolean canAct = true;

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
