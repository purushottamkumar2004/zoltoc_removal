package com.insightzz.alertService.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateAlertResponse {

    @Schema(description = "SUCCESS", example = "SUCCESS")
    private String status;

    @Schema(example = "Alert Created")
    private String message;

    @Schema(description = "New alert id (UUID); used by the buttons, the poll and the ACK", example = "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34")
    private String alertId;

}
