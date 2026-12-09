package com.insightzz.alertService.service.notify;

import com.insightzz.alertService.dto.CreateAlertResponse;
import com.insightzz.alertService.dto.RaiseAlarmResponse;
import com.insightzz.alertService.dto.ZoTokMessageRequest;
import com.insightzz.alertService.entity.DpcAlertEntity;
import com.insightzz.alertService.whatsapp.api.Notification;
import com.insightzz.alertService.whatsapp.api.NotificationKind;
import com.insightzz.alertService.whatsapp.api.SendResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * DPC UTCL-Baga on META, conveyor left on the default (ZOTOC): each DPC kind reaches the AlertNotifier once
 * with the right kind, toPhone and variables, and Zotoc is never called for DPC. Conveyor still uses Zotoc.
 */
@SpringBootTest(properties = "alerts.provider.dpc.UTCL-Baga=META")
class ProviderMetaDpcTests extends ProviderSwitchTestSupport {

    private Notification onlyNotification() {
        List<Notification> sent = notifications();
        assertThat(sent).hasSize(1);
        return sent.get(0);
    }

    @Test
    @DisplayName("NEW_ALERT -> AlertNotifier once, to the site list (toPhone null); Zotoc never")
    void newAlert() {
        CreateAlertResponse response = createDpc("Wheel Missing");

        assertThat(response.getStatus()).isEqualTo("SUCCESS");
        Notification n = onlyNotification();
        assertThat(n.kind()).isEqualTo(NotificationKind.NEW_ALERT);
        assertThat(n.product()).isEqualTo("DPC");
        assertThat(n.location()).isEqualTo(DPC_SITE);
        assertThat(n.alertId()).isEqualTo(response.getAlertId());
        assertThat(n.toPhone()).isNull();
        assertThat(n.variables())
                .containsEntry("alertId", response.getAlertId())
                .containsEntry("assetId", 101)
                .containsEntry("plant", DPC_SITE)
                .containsEntry("defectType", "Wheel Missing")
                .containsEntry("defectSide", "Left")
                .containsEntry("wheelNo", 4)
                .containsEntry("time", "09 Dec 10:15 AM")
                .containsEntry("defectImageUrl", IMAGE)
                .containsEntry("PRODUCT_TYPE", "DPC")
                .containsEntry("skipDefect", false);
        verifyNoInteractions(zoTokClient);
        // The alert is stored exactly as with Zotoc
        assertThat(dpcAlertRepository.findByAlertId(response.getAlertId()).orElseThrow().getStatus())
                .isEqualTo("DETECTED");
    }

    @Test
    @DisplayName("RE_ALERT_AFTER_SKIP -> AlertNotifier once with the previous skip; Zotoc never")
    void reAlertAfterSkip() {
        DpcAlertEntity previous = skippedDpc("Wheel Missing");

        CreateAlertResponse response = createDpc("Wheel Missing");

        Notification n = onlyNotification();
        assertThat(n.kind()).isEqualTo(NotificationKind.RE_ALERT_AFTER_SKIP);
        assertThat(n.alertId()).isEqualTo(response.getAlertId());
        assertThat(n.toPhone()).isNull();
        assertThat(n.variables())
                .containsEntry("skipDefect", true)
                .containsEntry("previousAlertId", previous.getAlertId())
                .containsEntry("previousAction", "Skip Defect")
                .containsEntry("skippedBy", "Skipper")
                .containsEntry("reAlertTitle", "Still detected after skip")
                .containsKey("skippedDate")
                .containsEntry("defectImageUrl", IMAGE);
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("REMINDER (scheduler) -> AlertNotifier once, same alertId, toPhone null; Zotoc never")
    void reminder() {
        DpcAlertEntity due = dpcDueForReminder();

        reminderScheduler.resendPendingDpcAlerts();

        Notification n = onlyNotification();
        assertThat(n.kind()).isEqualTo(NotificationKind.REMINDER);
        assertThat(n.location()).isEqualTo(DPC_SITE);
        assertThat(n.alertId()).isEqualTo(due.getAlertId());
        assertThat(n.toPhone()).isNull();
        assertThat(n.variables())
                .containsEntry("alertId", due.getAlertId())
                .containsEntry("defectImageUrl", IMAGE)
                .containsEntry("PRODUCT_TYPE", "DPC");
        assertThat(dpcAlertRepository.findByAlertId(due.getAlertId()).orElseThrow().getLastReminderSentAt())
                .isNotNull();
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("SKIP_CONFIRMED -> AlertNotifier once, to the presser's phone; Zotoc never")
    void skipConfirmed() {
        DpcAlertEntity alert = detectedDpc("Wheel Missing");

        alertService.action(press(alert.getAlertId(), "Skip Defect", "session-42"));

        Notification n = onlyNotification();
        assertThat(n.kind()).isEqualTo(NotificationKind.SKIP_CONFIRMED);
        assertThat(n.alertId()).isEqualTo(alert.getAlertId());
        assertThat(n.toPhone()).isEqualTo(PRESSER_PHONE);
        assertThat(n.variables())
                .containsKeys("time", "returnTime")
                .containsEntry("actionSender", Map.of("name", PRESSER_NAME, "empId", PRESSER_PHONE));
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("ACK SUCCESS -> ACTION_COMPLETED then ALERT_CLOSED, each once, to the presser; Zotoc never")
    void ackFollowUps() {
        DpcAlertEntity alert = pressedDpc("Raise Alarm");

        RaiseAlarmResponse response = ackSuccess(alert.getAlertId());

        assertThat(response.getStatus()).isEqualTo("SUCCESS");
        List<Notification> sent = notifications();
        assertThat(sent).extracting(Notification::kind)
                .containsExactly(NotificationKind.ACTION_COMPLETED, NotificationKind.ALERT_CLOSED);
        assertThat(sent).allSatisfy(n -> {
            assertThat(n.product()).isEqualTo("DPC");
            assertThat(n.location()).isEqualTo(DPC_SITE);
            assertThat(n.alertId()).isEqualTo(alert.getAlertId());
            assertThat(n.toPhone()).isEqualTo(PRESSER_PHONE);
            assertThat(n.variables())
                    .containsEntry("alert_id", alert.getAlertId())
                    .containsEntry("action", "Raise Alarm")
                    .containsEntry("PRODUCT_TYPE", "DPC");
        });
        assertThat(sent.get(0).variables()).containsEntry("status", "Raise Alarm Complete");
        assertThat(sent.get(1).variables()).containsEntry("status", "Alert Closed");
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("Meta failure or exception: logged, alert still created, no fallback to Zotoc")
    void metaFailureDoesNotFallBack() {
        when(alertNotifier.send(any())).thenReturn(SendResult.failure("HTTP 400 template not approved"));
        CreateAlertResponse failed = createDpc("Wheel Missing");

        when(alertNotifier.send(any())).thenThrow(new IllegalStateException("boom"));
        CreateAlertResponse thrown = createDpc("Wheel Loose");

        assertThat(failed.getStatus()).isEqualTo("SUCCESS");
        assertThat(thrown.getStatus()).isEqualTo("SUCCESS");
        assertThat(dpcAlertRepository.findByAlertId(failed.getAlertId())).isPresent();
        assertThat(dpcAlertRepository.findByAlertId(thrown.getAlertId())).isPresent();
        verify(alertNotifier, times(2)).send(any());
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("Mixed: DPC on META and conveyor on ZOTOC -> each goes its own way")
    void mixedDpcMetaConveyorZotoc() {
        CreateAlertResponse dpc = createDpc("Wheel Missing");
        CreateAlertResponse conveyor = createConveyor();

        assertThat(notifications()).singleElement().satisfies(n -> {
            assertThat(n.product()).isEqualTo("DPC");
            assertThat(n.alertId()).isEqualTo(dpc.getAlertId());
        });
        List<ZoTokMessageRequest> zotok = zotokMessages();
        assertThat(zotok).singleElement().satisfies(m -> {
            assertThat(m.getChannelId()).isEqualTo(CONVEYOR_CHANNEL);
            assertThat(m.getBot().getPrefilledVariables()).containsEntry("alertId", conveyor.getAlertId());
        });
    }
}
