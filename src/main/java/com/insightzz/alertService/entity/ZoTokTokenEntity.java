package com.insightzz.alertService.entity;



import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "zotok_token")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ZoTokTokenEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Lob
    @Column(name = "access_token", nullable = false,length = 2048)
    private String accessToken;

    @Column(name = "expiry_time", nullable = false)
    private Long expiryTime;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {

        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }

    }

}
