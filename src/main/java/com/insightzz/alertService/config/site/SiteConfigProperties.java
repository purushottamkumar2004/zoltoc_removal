package com.insightzz.alertService.config.site;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.convert.DurationUnit;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.temporal.ChronoUnit;

/**
 * {@code alerts.site-config.cache-ttl} (F19a): how long a site's settings are served from memory before they
 * are read from the database again, e.g. {@code 60s}, {@code 5m}; a plain number is seconds.
 * Missing, zero or negative means 60 seconds (the cache cannot be switched off).
 */
@Component
@ConfigurationProperties(prefix = "alerts.site-config")
public class SiteConfigProperties {

    public static final Duration DEFAULT_CACHE_TTL = Duration.ofSeconds(60);

    @DurationUnit(ChronoUnit.SECONDS)
    private Duration cacheTtl = DEFAULT_CACHE_TTL;

    public Duration getCacheTtl() {
        return cacheTtl;
    }

    public void setCacheTtl(Duration cacheTtl) {
        this.cacheTtl = cacheTtl == null || cacheTtl.isZero() || cacheTtl.isNegative()
                ? DEFAULT_CACHE_TTL : cacheTtl;
    }
}
