package com.insightzz.alertService.service.notify;

import com.insightzz.alertService.config.DpcSkipProperties;
import com.insightzz.alertService.entity.DpcAlertEntity;
import com.insightzz.alertService.whatsapp.api.Notification;
import com.insightzz.alertService.whatsapp.api.NotificationKind;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** F12: a configured alerts.dpc.skip-realert-after (here 1h) replaces the 3-day default. */
@SpringBootTest(properties = {
        "alerts.provider.dpc.UTCL-Baga=META",
        "alerts.dpc.skip-realert-after=1h"
})
class DpcSkipRealertConfiguredTests extends ProviderSwitchTestSupport {

    @Autowired
    DpcSkipProperties dpcSkipProperties;

    private Notification onlyNotification() {
        List<Notification> sent = notifications();
        assertThat(sent).hasSize(1);
        return sent.get(0);
    }

    @Test
    @DisplayName("Configured cutoff is read")
    void configuredCutoffIsRead() {
        assertThat(dpcSkipProperties.getSkipRealertAfter()).isEqualTo(Duration.ofHours(1));
    }

    @Test
    @DisplayName("Skip 2 hours ago (older than 1h) -> RE_ALERT_AFTER_SKIP")
    void skipOlderThanConfiguredCutoffReAlerts() {
        DpcAlertEntity previous = skippedDpc("Wheel Missing", DPC_SITE, LocalDateTime.now().minusHours(2));

        createDpc("Wheel Missing");

        Notification n = onlyNotification();
        assertThat(n.kind()).isEqualTo(NotificationKind.RE_ALERT_AFTER_SKIP);
        assertThat(n.variables()).containsEntry("previousAlertId", previous.getAlertId());
    }

    @Test
    @DisplayName("Skip 30 minutes ago (newer than 1h) -> NEW_ALERT")
    void skipNewerThanConfiguredCutoffSendsNewAlert() {
        skippedDpc("Wheel Missing", DPC_SITE, LocalDateTime.now().minusMinutes(30));

        createDpc("Wheel Missing");

        assertThat(onlyNotification().kind()).isEqualTo(NotificationKind.NEW_ALERT);
    }
}
