package com.insightzz.alertService.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LoginRequest {

    private String workspaceId;

    private String clientId;

    private String signature;

}
