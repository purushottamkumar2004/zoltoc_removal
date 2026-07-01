package com.insightzz.alertService.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateAlertResponse {

    private String status;

    private String message;

    private String alertId;

}
