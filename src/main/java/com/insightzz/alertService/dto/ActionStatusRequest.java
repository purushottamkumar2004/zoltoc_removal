package com.insightzz.alertService.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class ActionStatusRequest {
    @JsonProperty("alertId")
    private String alertId;
    @JsonProperty("assetId")
    private String assetId;
}
