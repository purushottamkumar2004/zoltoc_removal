package com.insightzz.alertService.service.notify;

import com.insightzz.alertService.config.DpcSkipProperties;
import com.insightzz.alertService.dto.CreateAlertResponse;
import com.insightzz.alertService.entity.BotConfigurationEntity;
import com.insightzz.alertService.entity.DpcAlertEntity;
import com.insightzz.alertService.enums.ProductType;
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

/**
 * F12 / Q8: re-alert after skip with alerts.dpc.skip-realert-after NOT set (default 3 days), DPC UTCL-Baga on META.
 * A matching skip (same plant, defect type, side, wheel) pressed at least the cutoff ago makes the next detection
 * RE_ALERT_AFTER_SKIP; a newer skip does not match and the detection goes out as a plain NEW_ALERT (nothing is
 * suppressed). A skip at another plant never matches.
 */
@SpringBootTest(properties = "alerts.provider.dpc.UTCL-Baga=META")
class DpcSkipRealertDefaultTests extends ProviderSwitchTestSupport {

    static final String OTHER_DPC_SITE = "UTCL-Other";

    @Autowired
    DpcSkipProperties dpcSkipProperties;

    private Notification onlyNotification() {
        List<Notification> sent = notifications();
        assertThat(sent).hasSize(1);
        return sent.get(0);
    }

    @Test
    @DisplayName("Default cutoff is 3 days when the key is missing")
    void defaultCutoffIsThreeDays() {
        assertThat(dpcSkipProperties.getSkipRealertAfter()).isEqualTo(Duration.ofDays(3));
    }

    @Test
    @DisplayName("Skip older than 3 days -> RE_ALERT_AFTER_SKIP with that skip")
    void skipOlderThanCutoffReAlerts() {
        DpcAlertEntity previous = skippedDpc("Wheel Missing", DPC_SITE, LocalDateTime.now().minusDays(3).minusHours(1));

        CreateAlertResponse response = createDpc("Wheel Missing");

        Notification n = onlyNotification();
        assertThat(n.kind()).isEqualTo(NotificationKind.RE_ALERT_AFTER_SKIP);
        assertThat(n.alertId()).isEqualTo(response.getAlertId());
        assertThat(n.variables())
                .containsEntry("skipDefect", true)
                .containsEntry("previousAlertId", previous.getAlertId())
                .containsEntry("reAlertTitle", "Still detected after skip");
    }

    @Test
    @DisplayName("Skip newer than 3 days -> plain NEW_ALERT, still sent and stored (no suppression)")
    void skipNewerThanCutoffSendsNewAlert() {
        skippedDpc("Wheel Missing", DPC_SITE, LocalDateTime.now().minusDays(2));

        CreateAlertResponse response = createDpc("Wheel Missing");

        assertThat(response.getStatus()).isEqualTo("SUCCESS");
        Notification n = onlyNotification();
        assertThat(n.kind()).isEqualTo(NotificationKind.NEW_ALERT);
        assertThat(n.variables())
                .containsEntry("skipDefect", false)
                .containsEntry("previousAlertId", null);
        assertThat(dpcAlertRepository.findByAlertId(response.getAlertId()).orElseThrow().getStatus())
                .isEqualTo("DETECTED");
    }

    @Test
    @DisplayName("Skip 5 minutes ago (the old testing cutoff) -> NEW_ALERT now")
    void skipFiveMinutesAgoNoLongerReAlerts() {
        skippedDpc("Wheel Missing", DPC_SITE, LocalDateTime.now().minusMinutes(10));

        createDpc("Wheel Missing");

        assertThat(onlyNotification().kind()).isEqualTo(NotificationKind.NEW_ALERT);
    }

    @Test
    @DisplayName("Matching old skip at ANOTHER plant -> no effect, NEW_ALERT")
    void skipAtOtherPlantHasNoEffect() {
        addDpcBot(OTHER_DPC_SITE);
        skippedDpc("Wheel Missing", OTHER_DPC_SITE, LocalDateTime.now().minusDays(10));

        createDpc("Wheel Missing");

        Notification n = onlyNotification();
        assertThat(n.kind()).isEqualTo(NotificationKind.NEW_ALERT);
        assertThat(n.variables()).containsEntry("skipDefect", false);
    }

    @Test
    @DisplayName("Old skips at both plants -> the own plant's skip is used, even if the other one is more recent")
    void ownPlantSkipIsUsed() {
        addDpcBot(OTHER_DPC_SITE);
        DpcAlertEntity own = skippedDpc("Wheel Missing", DPC_SITE, LocalDateTime.now().minusDays(10));
        skippedDpc("Wheel Missing", OTHER_DPC_SITE, LocalDateTime.now().minusDays(4));

        createDpc("Wheel Missing");

        Notification n = onlyNotification();
        assertThat(n.kind()).isEqualTo(NotificationKind.RE_ALERT_AFTER_SKIP);
        assertThat(n.variables()).containsEntry("previousAlertId", own.getAlertId());
    }

    @Test
    @DisplayName("Old skip of a different defect type -> NEW_ALERT (unchanged matching)")
    void differentDefectTypeDoesNotMatch() {
        skippedDpc("Brake Shoe Missing", DPC_SITE, LocalDateTime.now().minusDays(10));

        createDpc("Wheel Missing");

        assertThat(onlyNotification().kind()).isEqualTo(NotificationKind.NEW_ALERT);
    }

    private void addDpcBot(String location) {
        botConfigurationRepository.save(BotConfigurationEntity.builder()
                .product(ProductType.DPC).projectLocation(location).plantName(location)
                .channelId("other-channel").botCode("other-bot").active(true).build());
    }
}
