package com.insightzz.alertService.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AlertStatusResponse {
    private String alertId;

    private String productType;

    private String assetId;

    private String plant;

    private String status;

    private String action;

    private String actionTime;

    private ActionSenderDTO actionSender;
}
