package com.insightzz.alertService.entity;

import com.insightzz.alertService.enums.ProductType;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "alert_master")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AlertMasterEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "alert_id", nullable = false, unique = true)
    private String alertId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProductType product;

    @Column(name = "project_location", nullable = false)
    private String projectLocation;

    @Column(nullable = false)
    private String status;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}