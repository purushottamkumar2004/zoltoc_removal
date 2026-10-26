package com.insightzz.alertService.dto;

import lombok.Data;

@Data
public class RaiseAlarmRequest {
    private String alertId;
    private String location;

    private String status;
    private String feedback;
}

