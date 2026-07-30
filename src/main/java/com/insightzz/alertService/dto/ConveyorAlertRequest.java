package com.insightzz.alertService.dto;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConveyorAlertRequest {

    private Integer assetId;

    private String plant;

    private String defectType;

    private String defectSize;

    private String defectSide;

    private String defectReason;

    private String defectImageUrl;

    private String createDateTime;

}
