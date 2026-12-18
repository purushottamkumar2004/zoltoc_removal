package com.insightzz.alertService.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "DPC defect (payload of a DPC create request)")
public class DpcAlertRequest {
    @Schema(description = "Defect row id on the plant (ID)", example = "101")
    private Integer assetId;

    @Schema(description = "Plant name; the plant polls with this name", example = "UTCL-Baga")
    private String plant;

    @Schema(example = "Wheel Missing")
    private String defectType;

    //private String defectSize;

    @Schema(example = "LEFT")
    private String defectSide;

   // private String defectReason;

    @Schema(description = "Wheel number (shown as Wheel Number)", example = "3")
    private Integer wheelCount;

    @Schema(description = "Public HTTPS link to the defect image (JPEG/PNG, at most 5 MB for Meta; Baga SAS links expire after 7 days)", example = "https://upload.wikimedia.org/wikipedia/commons/3/3f/Fronalpstock_big.jpg")
    private String defectImageUrl;

    @Schema(description = "Detection time, yyyy-MM-dd HH:mm:ss (IST)", example = "2026-12-15 20:15:00")
    private String createDateTime;
}
