package com.insightzz.alertService.config;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableFeignClients(
        basePackages = {
                "com.insightzz.conveyorService.client"
        }
)
public class FeignConfig {

}
