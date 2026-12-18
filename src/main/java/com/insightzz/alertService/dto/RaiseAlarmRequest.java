package com.insightzz.alertService.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Plant ACK for the action it received from the poll")
public class RaiseAlarmRequest {
    @Schema(description = "alertId from the poll answer", example = "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34")
    private String alertId;
    @Schema(description = "Site (not used; the alert is found by alertId)", example = "UTCL-Baga")
    private String location;

    @Schema(description = "SUCCESS closes the alert; any other value records a failure (the plant sends FAILURE)", example = "SUCCESS")
    private String status;
    @Schema(description = "Free text from the plant, stored on the alert (DPC)", example = "Alarm raised for 120 s")
    private String feedback;
}

