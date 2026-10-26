package com.insightzz.alertService.dto;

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
    private String status;

    //private String message;
    private String productType;

    private String alertId;
    private String feedback;
}
