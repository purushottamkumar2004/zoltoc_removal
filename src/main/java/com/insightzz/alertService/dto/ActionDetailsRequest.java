package com.insightzz.alertService.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class ActionDetailsRequest {
    @JsonProperty("alert_id")
    private String alertId;
    @JsonProperty("assetId")
    private String assetId;
}
