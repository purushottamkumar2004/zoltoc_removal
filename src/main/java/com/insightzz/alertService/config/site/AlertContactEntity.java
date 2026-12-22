package com.insightzz.alertService.config.site;

import jakarta.persistence.*;
import lombok.*;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/** One person; a phone number is stored once (DATABASE.md 2.3). Schema: Flyway V2. */
@Entity
@Table(name = "alert_contact")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AlertContactEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Digits with country code, e.g. 919XXXXXXXXX. */
    @Column(name = "phone_e164", length = 20, nullable = false)
    private String phoneE164;

    @Column(name = "name", length = 150)
    private String name;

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
