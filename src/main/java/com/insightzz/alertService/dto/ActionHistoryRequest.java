package com.insightzz.alertService.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class ActionHistoryRequest {
    @JsonProperty("alertId")
    private String alertId;
    @JsonProperty("assetId")
    private String assetId;
}
