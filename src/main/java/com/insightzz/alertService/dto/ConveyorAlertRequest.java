package com.insightzz.alertService.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Conveyor defect (payload of a CONVEYOR create request)")
public class ConveyorAlertRequest {

    @Schema(example = "205")
    private Integer assetId;

    @Schema(example = "Conveyor-Site-1")
    private String plant;

    @Schema(example = "Belt Tear")
    private String defectType;

    @Schema(example = "45 mm")
    private String defectSize;

    @Schema(example = "TOP")
    private String defectSide;

    @Schema(description = "Shown in the alert as the reason", example = "Longitudinal tear near splice")
    private String defectReason;

    @Schema(description = "Public HTTPS link to the defect image", example = "https://upload.wikimedia.org/wikipedia/commons/3/3f/Fronalpstock_big.jpg")
    private String defectImageUrl;

    @Schema(description = "Detection time, yyyy-MM-dd HH:mm:ss (IST)", example = "2026-12-15 20:15:00")
    private String createDateTime;

}
