package com.insightzz.alertService.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DpcAlertRequest {
    private Integer assetId;

    private String plant;

    private String defectType;

    //private String defectSize;

    private String defectSide;

   // private String defectReason;

    private Integer wheelCount;

    private String defectImageUrl;

    private String createDateTime;
}
