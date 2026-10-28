package com.insightzz.alertService.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@ToString
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ActionResponse {
    private String status;

    private String message;

    private String assetId;

    private String productType;

    private String alertId;

    private String actionSenderName;
    private String actionTime;
}
