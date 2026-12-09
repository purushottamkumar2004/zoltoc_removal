package com.insightzz.alertService.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables the @Scheduled jobs (DPC reminder scheduler).
 * On unless alerts.scheduling.enabled=false (the property is missing in production,
 * so production keeps scheduling on); the test properties switch it off.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(
        name = "alerts.scheduling.enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class SchedulingConfig {

}
