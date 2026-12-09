package com.insightzz.alertService.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** alerts.dpc.skip-realert-after (F12), bound the way Spring binds application.properties. */
class DpcSkipPropertiesTest {

    private static DpcSkipProperties bind(Map<String, String> props) {
        return new Binder(new MapConfigurationPropertySource(props))
                .bind("alerts.dpc", DpcSkipProperties.class)
                .orElseGet(DpcSkipProperties::new);
    }

    @Test
    void missingKeyMeansThreeDays() {
        assertThat(bind(Map.of()).getSkipRealertAfter()).isEqualTo(Duration.ofDays(3));
        assertThat(new DpcSkipProperties().getSkipRealertAfter()).isEqualTo(Duration.ofDays(3));
    }

    @Test
    void emptyValueMeansThreeDays() {
        assertThat(bind(Map.of("alerts.dpc.skip-realert-after", "")).getSkipRealertAfter())
                .isEqualTo(Duration.ofDays(3));
    }

    @Test
    void configuredDurationIsUsed() {
        assertThat(bind(Map.of("alerts.dpc.skip-realert-after", "3d")).getSkipRealertAfter())
                .isEqualTo(Duration.ofDays(3));
        assertThat(bind(Map.of("alerts.dpc.skip-realert-after", "12h")).getSkipRealertAfter())
                .isEqualTo(Duration.ofHours(12));
        assertThat(bind(Map.of("alerts.dpc.skip-realert-after", "30m")).getSkipRealertAfter())
                .isEqualTo(Duration.ofMinutes(30));
        assertThat(bind(Map.of("alerts.dpc.skipRealertAfter", "PT2H")).getSkipRealertAfter())
                .isEqualTo(Duration.ofHours(2));
    }

    @Test
    void nullSetterKeepsDefault() {
        DpcSkipProperties p = new DpcSkipProperties();
        p.setSkipRealertAfter(null);
        assertThat(p.getSkipRealertAfter()).isEqualTo(Duration.ofDays(3));
    }
}
