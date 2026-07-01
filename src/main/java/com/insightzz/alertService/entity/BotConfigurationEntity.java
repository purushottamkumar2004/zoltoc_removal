package com.insightzz.alertService.entity;

import com.insightzz.alertService.enums.ProductType;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "bot_configuration",
        uniqueConstraints = {
                @UniqueConstraint(
                        columnNames = {
                                "product",
                                "project_location"
                        })
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BotConfigurationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProductType product;

    @Column(name = "project_location", nullable = false)
    private String projectLocation;

    @Column(name = "plant_name", nullable = false)
    private String plantName;

    @Column(name = "channel_id", nullable = false)
    private String channelId;

    @Column(name = "bot_code", nullable = false)
    private String botCode;

    @Column(nullable = false)
    private Boolean active;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    public void onCreate() {

        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();

        if (active == null) {
            active = true;
        }
    }

    @PreUpdate
    public void onUpdate() {

        updatedAt = LocalDateTime.now();

    }

}
