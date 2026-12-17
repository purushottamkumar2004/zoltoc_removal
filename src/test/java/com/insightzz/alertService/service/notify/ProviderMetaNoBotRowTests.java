package com.insightzz.alertService.service.notify;

import com.insightzz.alertService.dto.ActionResponse;
import com.insightzz.alertService.dto.CreateAlertResponse;
import com.insightzz.alertService.dto.RaiseAlarmResponse;
import com.insightzz.alertService.entity.ConveyorAlertEntity;
import com.insightzz.alertService.entity.DpcAlertEntity;
import com.insightzz.alertService.whatsapp.api.Notification;
import com.insightzz.alertService.whatsapp.api.NotificationKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * F18: a site on META needs no bot_configuration row. Both test sites on META and the bot_configuration
 * table empty: every send still reaches the AlertNotifier, Zotoc is never called, nothing throws.
 */
@SpringBootTest(properties = {
        "alerts.provider.dpc.UTCL-Baga=META",
        "alerts.provider.conveyor.UTCL-Dhar=META"
})
class ProviderMetaNoBotRowTests extends ProviderSwitchTestSupport {

    @BeforeEach
    void noBotRows() {
        botConfigurationRepository.deleteAll();
        assertThat(botConfigurationRepository.count()).isZero();
    }

    // ---------- DPC ----------

    @Test
    @DisplayName("DPC create, no bot row -> NEW_ALERT via AlertNotifier, alert saved DETECTED; Zotoc never")
    void dpcNewAlert() {
        CreateAlertResponse response = createDpc("Wheel Missing");

        assertThat(response.getStatus()).isEqualTo("SUCCESS");
        assertThat(notifications()).singleElement().satisfies(n -> {
            assertThat(n.kind()).isEqualTo(NotificationKind.NEW_ALERT);
            assertThat(n.product()).isEqualTo("DPC");
            assertThat(n.location()).isEqualTo(DPC_SITE);
            assertThat(n.alertId()).isEqualTo(response.getAlertId());
            assertThat(n.toPhone()).isNull();
        });
        assertThat(dpcAlertRepository.findByAlertId(response.getAlertId()).orElseThrow().getStatus())
                .isEqualTo("DETECTED");
        assertThat(alertMasterRepository.findByAlertId(response.getAlertId())).isPresent();
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("DPC re-alert after skip, no bot row -> RE_ALERT_AFTER_SKIP via AlertNotifier; Zotoc never")
    void dpcReAlertAfterSkip() {
        DpcAlertEntity previous = skippedDpc("Wheel Missing");

        CreateAlertResponse response = createDpc("Wheel Missing");

        assertThat(response.getStatus()).isEqualTo("SUCCESS");
        assertThat(notifications()).singleElement().satisfies(n -> {
            assertThat(n.kind()).isEqualTo(NotificationKind.RE_ALERT_AFTER_SKIP);
            assertThat(n.location()).isEqualTo(DPC_SITE);
            assertThat(n.variables())
                    .containsEntry("skipDefect", true)
                    .containsEntry("previousAlertId", previous.getAlertId());
        });
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("DPC reminder, no bot row -> REMINDER via AlertNotifier, reminder time stored; Zotoc never")
    void dpcReminder() {
        DpcAlertEntity due = dpcDueForReminder();

        reminderScheduler.resendPendingDpcAlerts();

        assertThat(notifications()).singleElement().satisfies(n -> {
            assertThat(n.kind()).isEqualTo(NotificationKind.REMINDER);
            assertThat(n.location()).isEqualTo(DPC_SITE);
            assertThat(n.alertId()).isEqualTo(due.getAlertId());
        });
        assertThat(dpcAlertRepository.findByAlertId(due.getAlertId()).orElseThrow().getLastReminderSentAt())
                .isNotNull();
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("DPC Skip Defect, no bot row -> SKIP_CONFIRMED via AlertNotifier to the presser; Zotoc never")
    void dpcSkipConfirmed() {
        DpcAlertEntity alert = detectedDpc("Wheel Missing");

        ActionResponse response = alertService.action(press(alert.getAlertId(), "Skip Defect", "session-42"));

        assertThat(response.getStatus()).isEqualTo("SUCCESS");
        assertThat(notifications()).singleElement().satisfies(n -> {
            assertThat(n.kind()).isEqualTo(NotificationKind.SKIP_CONFIRMED);
            assertThat(n.location()).isEqualTo(DPC_SITE);
            assertThat(n.toPhone()).isEqualTo(PRESSER_PHONE);
        });
        assertThat(dpcAlertRepository.findByAlertId(alert.getAlertId()).orElseThrow().getStatus())
                .isEqualTo("ACTION_RECEIVED");
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("DPC ACK SUCCESS, no bot row -> ACTION_COMPLETED + ALERT_CLOSED via AlertNotifier; Zotoc never")
    void dpcAckFollowUps() {
        DpcAlertEntity alert = pressedDpc("Raise Alarm");

        RaiseAlarmResponse response = ackSuccess(alert.getAlertId());

        assertThat(response.getStatus()).isEqualTo("SUCCESS");
        List<Notification> sent = notifications();
        assertThat(sent).extracting(Notification::kind)
                .containsExactly(NotificationKind.ACTION_COMPLETED, NotificationKind.ALERT_CLOSED);
        assertThat(sent).allSatisfy(n -> {
            assertThat(n.location()).isEqualTo(DPC_SITE);
            assertThat(n.toPhone()).isEqualTo(PRESSER_PHONE);
        });
        assertThat(dpcAlertRepository.findByAlertId(alert.getAlertId()).orElseThrow().getStatus())
                .isEqualTo("ACTION_COMPLETED");
        verifyNoInteractions(zoTokClient);
    }

    // ---------- conveyor ----------

    @Test
    @DisplayName("Conveyor create, no bot row -> NEW_ALERT via AlertNotifier, alert saved DETECTED; Zotoc never")
    void conveyorNewAlert() {
        CreateAlertResponse response = createConveyor();

        assertThat(response.getStatus()).isEqualTo("SUCCESS");
        assertThat(notifications()).singleElement().satisfies(n -> {
            assertThat(n.kind()).isEqualTo(NotificationKind.NEW_ALERT);
            assertThat(n.product()).isEqualTo("CONVEYOR");
            assertThat(n.location()).isEqualTo(CONVEYOR_SITE);
            assertThat(n.alertId()).isEqualTo(response.getAlertId());
            assertThat(n.toPhone()).isNull();
        });
        assertThat(conveyorAlertRepository.findByAlertId(response.getAlertId()).orElseThrow().getStatus())
                .isEqualTo("DETECTED");
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("Conveyor ACK SUCCESS, no bot row -> ACTION_COMPLETED + ALERT_CLOSED via AlertNotifier; Zotoc never")
    void conveyorAckFollowUps() {
        ConveyorAlertEntity alert = pressedConveyor("Raise Alarm");

        RaiseAlarmResponse response = ackSuccess(alert.getAlertId());

        assertThat(response.getStatus()).isEqualTo("SUCCESS");
        List<Notification> sent = notifications();
        assertThat(sent).extracting(Notification::kind)
                .containsExactly(NotificationKind.ACTION_COMPLETED, NotificationKind.ALERT_CLOSED);
        assertThat(sent).allSatisfy(n -> {
            assertThat(n.product()).isEqualTo("CONVEYOR");
            assertThat(n.location()).isEqualTo(CONVEYOR_SITE);
            assertThat(n.toPhone()).isEqualTo(PRESSER_PHONE);
        });
        assertThat(conveyorAlertRepository.findByAlertId(alert.getAlertId()).orElseThrow().getStatus())
                .isEqualTo("ACTION_COMPLETED");
        verifyNoInteractions(zoTokClient);
    }
}
