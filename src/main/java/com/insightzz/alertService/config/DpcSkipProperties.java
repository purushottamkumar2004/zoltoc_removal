package com.insightzz.alertService.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * {@code alerts.dpc.skip-realert-after} (F12, Q8): how long ago a matching "Skip Defect" must have been pressed
 * before a new detection of the same defect is sent as RE_ALERT_AFTER_SKIP instead of NEW_ALERT (CONTRACTS 5).
 * <p>
 * A Spring Boot duration, e.g. {@code 3d}, {@code 72h}, {@code 30m}. Missing or empty means 3 days.
 */
@Component
@ConfigurationProperties(prefix = "alerts.dpc")
public class DpcSkipProperties {

    public static final Duration DEFAULT_SKIP_REALERT_AFTER = Duration.ofDays(3);

    private Duration skipRealertAfter = DEFAULT_SKIP_REALERT_AFTER;

    public Duration getSkipRealertAfter() {
        return skipRealertAfter;
    }

    public void setSkipRealertAfter(Duration skipRealertAfter) {
        this.skipRealertAfter = skipRealertAfter == null ? DEFAULT_SKIP_REALERT_AFTER : skipRealertAfter;
    }
}
