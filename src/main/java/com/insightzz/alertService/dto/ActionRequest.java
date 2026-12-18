package com.insightzz.alertService.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.insightzz.alertService.enums.ProductType;
import lombok.Data;

@Data
@Schema(description = "A button press as sent by the Zotoc bot")
public class ActionRequest {
    @JsonProperty("alertId")
    @Schema(description = "Alert the button belongs to", example = "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34")
    private String alertId;
    @JsonProperty("assetId")
    @Schema(description = "Asset id (not used for the lookup)", example = "101")
    private String assetId;
    @JsonProperty("sessionId")
    @Schema(description = "Reply address of the presser (Zotoc session; on Meta the phone); stored as action_by", example = "919800000001")
    private String sessionId;
    @JsonProperty("action")
    @Schema(description = "Button value", allowableValues = {"Raise Alarm", "Skip Defect", "False Defect"}, example = "Raise Alarm")
    private String action;

    @Schema(description = "Who pressed")
    private ActionSenderDTO actionSender;

}
