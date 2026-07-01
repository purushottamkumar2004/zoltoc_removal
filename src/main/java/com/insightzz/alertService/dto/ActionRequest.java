package com.insightzz.alertService.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.insightzz.alertService.enums.ProductType;
import lombok.Data;

@Data
public class ActionRequest {
    @JsonProperty("alertId")
    private String alertId;
    @JsonProperty("assetId")
    private String assetId;
    @JsonProperty("sessionId")
    private String sessionId;
    @JsonProperty("action")
    private String action;

    private ActionSenderDTO actionSender;

}
