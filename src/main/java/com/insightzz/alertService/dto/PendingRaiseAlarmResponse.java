package com.insightzz.alertService.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PendingRaiseAlarmResponse {
    @Schema(description = "SUCCESS (one pending action) or NO_DATA (nothing pending; other fields null)", allowableValues = {"SUCCESS", "NO_DATA"}, example = "SUCCESS")
    private String status;

    @Schema(example = "DPC")
    private String productType;

    @Schema(description = "Send it back in the ACK", example = "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34")
    private String alertId;

    @Schema(example = "101")
    private String assetId;

    @Schema(description = "What the plant must do", allowableValues = {"Raise Alarm", "Skip Defect", "False Defect"}, example = "Raise Alarm")
    private String action;

    @Schema(description = "Who pressed", example = "Ravi Kumar")
    private String action_sender_name;

    @Schema(description = "When the button was pressed (ISO local time, IST)", type = "string", example = "2026-12-15T20:16:05.412")
    private LocalDateTime action_time;
}
