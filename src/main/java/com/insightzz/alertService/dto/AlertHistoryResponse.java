package com.insightzz.alertService.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AlertHistoryResponse {
    private String alertId;

    private String productType;

    private String assetId;

    private String plant;

    private String action;

    private String status;

    private String actionTime;

    private String completedTime;

    private ActionSenderDTO actionSender;
}
