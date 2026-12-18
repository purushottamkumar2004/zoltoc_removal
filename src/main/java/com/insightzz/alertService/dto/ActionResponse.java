package com.insightzz.alertService.dto;

import io.swagger.v3.oas.annotations.media.Schema;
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
    @Schema(description = "SUCCESS (stored, pending for the plant) or IGNORED (alert already had an action)", allowableValues = {"SUCCESS", "IGNORED"}, example = "SUCCESS")
    private String status;

    @Schema(example = "Action received successfully")
    private String message;

    @Schema(example = "101")
    private String assetId;

    @Schema(example = "DPC")
    private String productType;

    @Schema(example = "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34")
    private String alertId;

    @Schema(description = "Who pressed (for IGNORED: who pressed first)", example = "Ravi Kumar")
    private String actionSenderName;
    @Schema(description = "Time of the stored action, dd MMM h:mm a", example = "15 Dec 8:16 PM")
    private String actionTime;
}
