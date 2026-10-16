package com.insightzz.alertService.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RaiseAlarmResponse {
    private String status;

    //private String message;
    private String productType;

    private String alertId;
}
