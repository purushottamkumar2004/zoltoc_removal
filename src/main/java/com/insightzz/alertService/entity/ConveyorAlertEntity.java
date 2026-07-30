package com.insightzz.alertService.entity;


import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "conveyor_alert")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConveyorAlertEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "alert_id", nullable = false, unique = true)
    private String alertId;

    @Column(name = "asset_id", nullable = false)
    private String assetId;

    @Column(nullable = false)
    private String plant;

    @Column(name = "defect_type")
    private String defectType;

    @Column(name = "defect_size")
    private String defectSize;

    @Column(name = "defect_side")
    private String defectSide;

    @Column(name = "defect_reason")
    private String defectReason;

    @Column(name = "distance")
    private String distance;

    @Column(name = "defect_image_url", columnDefinition = "TEXT")
    private String defectImageUrl;

    @Column(nullable = false)
    private String status;

    @Column
    private String action;

    @Column(name = "action_by")
    private String actionBy;

    @Column(name = "action_sender_name")
    private String actionSenderName;

    @Column(name = "action_sender_phone")
    private String actionSenderPhone;

    @Column(name = "is_alert_sync")
    private Integer isAlertSync;

    @Column(name = "action_time")
    private LocalDateTime actionTime;

    @Column(name = "completed_time")
    private LocalDateTime completedTime;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {

        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();

        if (status == null) {
            status = "DETECTED";
        }

        if (isAlertSync == null) {
            isAlertSync = 1;
        }

    }

    @PreUpdate
    public void preUpdate() {

        updatedAt = LocalDateTime.now();

    }

}
