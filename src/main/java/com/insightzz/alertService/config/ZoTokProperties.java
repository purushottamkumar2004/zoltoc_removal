package com.insightzz.alertService.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "zotok")
public class ZoTokProperties {

    private String messageUrl;

    private String loginUrl;

    private String workspaceId;

    private String clientId;

    private String signature;

}
