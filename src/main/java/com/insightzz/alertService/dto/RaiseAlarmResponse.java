package com.insightzz.alertService.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RaiseAlarmResponse {
    @Schema(allowableValues = {"SUCCESS", "FAILURE"}, example = "SUCCESS")
    private String status;

    //private String message;
    @Schema(description = "Omitted when the alertId is unknown", example = "DPC")
    private String productType;

    @Schema(description = "Only on SUCCESS", example = "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34")
    private String alertId;
    @Schema(description = "Stored feedback; only on SUCCESS", example = "Alarm raised for 120 s")
    private String feedback;
}
