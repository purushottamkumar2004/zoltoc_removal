package com.insightzz.alertService.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PendingRaiseAlarmResponse {
    private String status;

    private String productType;

    private String alertId;

    private String assetId;

    private String action;

    private String action_sender_name;

    private LocalDateTime action_time;
}
