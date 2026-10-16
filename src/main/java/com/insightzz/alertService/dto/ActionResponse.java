package com.insightzz.alertService.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ActionResponse {
    private String status;

    private String message;

    private String assetId;

    private String productType;

    private String alertId;
}
