package com.insightzz.alertService.service.notify;

import com.insightzz.alertService.dto.CreateAlertResponse;
import com.insightzz.alertService.dto.ZoTokMessageRequest;
import com.insightzz.alertService.entity.ConveyorAlertEntity;
import com.insightzz.alertService.entity.DpcAlertEntity;
import com.insightzz.alertService.whatsapp.api.ButtonActionListener;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * No alerts.provider.* key at all (production today): all 8 send sites go to Zotoc with the same request
 * as before F5, and the Meta notifier is never called (CONTRACTS 11).
 */
@SpringBootTest
class ProviderZotocDefaultTests extends ProviderSwitchTestSupport {

    @Autowired
    ApplicationContext context;

    @Test
    @DisplayName("DPC NEW_ALERT -> Zotoc: site channel + bot, no session, same variables")
    void dpcNewAlert() {
        CreateAlertResponse response = createDpc("Wheel Missing");

        List<ZoTokMessageRequest> sent = zotokMessages();
        assertThat(sent).hasSize(1);
        ZoTokMessageRequest m = sent.get(0);
        assertThat(m.getChannelId()).isEqualTo(DPC_CHANNEL);
        assertThat(m.getSessionId()).isNull();
        assertThat(m.getBot().getCode()).isEqualTo(DPC_BOT);
        assertThat(m.getBot().getPrefilledVariables())
                .containsEntry("alertId", response.getAlertId())
                .containsEntry("assetId", 101)
                .containsEntry("plant", DPC_SITE)
                .containsEntry("wheelNo", 4)
                .containsEntry("defectImageUrl", IMAGE)
                .containsEntry("PRODUCT_TYPE", "DPC")
                .containsEntry("skipDefect", false)
                .containsEntry("time", "09 Dec 10:15 AM");
        verifyNoInteractions(alertNotifier);
    }

    @Test
    @DisplayName("DPC RE_ALERT_AFTER_SKIP -> Zotoc with skipDefect=true and the previous skip")
    void dpcReAlert() {
        DpcAlertEntity previous = skippedDpc("Wheel Missing");

        createDpc("Wheel Missing");

        List<ZoTokMessageRequest> sent = zotokMessages();
        assertThat(sent).hasSize(1);
        assertThat(sent.get(0).getSessionId()).isNull();
        assertThat(sent.get(0).getBot().getPrefilledVariables())
                .containsEntry("skipDefect", true)
                .containsEntry("previousAlertId", previous.getAlertId())
                .containsEntry("skippedBy", "Skipper")
                .containsEntry("reAlertTitle", "Still detected after skip");
        verifyNoInteractions(alertNotifier);
    }

    @Test
    @DisplayName("DPC REMINDER (scheduler) -> Zotoc, same alertId, no session")
    void dpcReminder() {
        DpcAlertEntity due = dpcDueForReminder();

        reminderScheduler.resendPendingDpcAlerts();

        List<ZoTokMessageRequest> sent = zotokMessages();
        assertThat(sent).hasSize(1);
        assertThat(sent.get(0).getChannelId()).isEqualTo(DPC_CHANNEL);
        assertThat(sent.get(0).getSessionId()).isNull();
        assertThat(sent.get(0).getBot().getPrefilledVariables())
                .containsEntry("alertId", due.getAlertId())
                .containsEntry("PRODUCT_TYPE", "DPC");
        assertThat(dpcAlertRepository.findByAlertId(due.getAlertId()).orElseThrow().getLastReminderSentAt())
                .isNotNull();
        verifyNoInteractions(alertNotifier);
    }

    @Test
    @DisplayName("DPC SKIP_CONFIRMED -> Zotoc, reply to the presser's session")
    void dpcSkipConfirmed() {
        DpcAlertEntity alert = detectedDpc("Wheel Missing");

        alertService.action(press(alert.getAlertId(), "Skip Defect", "session-42"));

        List<ZoTokMessageRequest> sent = zotokMessages();
        assertThat(sent).hasSize(1);
        assertThat(sent.get(0).getChannelId()).isEqualTo(DPC_CHANNEL);
        assertThat(sent.get(0).getSessionId()).isEqualTo("session-42");
        assertThat(sent.get(0).getBot().getPrefilledVariables())
                .containsKeys("time", "returnTime")
                .containsEntry("actionSender", Map.of("name", PRESSER_NAME, "empId", PRESSER_PHONE));
        verifyNoInteractions(alertNotifier);
    }

    @Test
    @DisplayName("DPC ACTION_COMPLETED + ALERT_CLOSED -> Zotoc, reply to the presser's session")
    void dpcAckFollowUps() {
        DpcAlertEntity alert = pressedDpc("Raise Alarm");

        ackSuccess(alert.getAlertId());

        List<ZoTokMessageRequest> sent = zotokMessages();
        assertThat(sent).hasSize(2);
        assertThat(sent).allSatisfy(m -> {
            assertThat(m.getChannelId()).isEqualTo(DPC_CHANNEL);
            assertThat(m.getSessionId()).isEqualTo(alert.getActionBy());
            assertThat(m.getBot().getCode()).isEqualTo(DPC_BOT);
        });
        assertThat(sent.get(0).getBot().getPrefilledVariables()).containsEntry("status", "Raise Alarm Complete");
        assertThat(sent.get(1).getBot().getPrefilledVariables()).containsEntry("status", "Alert Closed");
        verifyNoInteractions(alertNotifier);
    }

    @Test
    @DisplayName("Conveyor NEW_ALERT -> Zotoc: conveyor channel + bot, no session, same variables")
    void conveyorNewAlert() {
        CreateAlertResponse response = createConveyor();

        List<ZoTokMessageRequest> sent = zotokMessages();
        assertThat(sent).hasSize(1);
        ZoTokMessageRequest m = sent.get(0);
        assertThat(m.getChannelId()).isEqualTo(CONVEYOR_CHANNEL);
        assertThat(m.getSessionId()).isNull();
        assertThat(m.getBot().getCode()).isEqualTo(CONVEYOR_BOT);
        assertThat(m.getBot().getPrefilledVariables())
                .containsEntry("alertId", response.getAlertId())
                .containsEntry("defectAlertReason", "Edge damage")
                .containsEntry("defectSize", "12mm")
                .containsEntry("time", "2026-12-09 10:20:00")
                .containsEntry("PRODUCT_TYPE", "CONVEYOR");
        verifyNoInteractions(alertNotifier);
    }

    @Test
    @DisplayName("Conveyor ACTION_COMPLETED + ALERT_CLOSED -> Zotoc, reply to the presser's session")
    void conveyorAckFollowUps() {
        ConveyorAlertEntity alert = pressedConveyor("Raise Alarm");

        ackSuccess(alert.getAlertId());

        List<ZoTokMessageRequest> sent = zotokMessages();
        assertThat(sent).hasSize(2);
        assertThat(sent).allSatisfy(m -> {
            assertThat(m.getChannelId()).isEqualTo(CONVEYOR_CHANNEL);
            assertThat(m.getSessionId()).isEqualTo(alert.getActionBy());
            assertThat(m.getBot().getCode()).isEqualTo(CONVEYOR_BOT);
        });
        assertThat(sent.get(0).getBot().getPrefilledVariables()).containsEntry("status", "Action Completed");
        assertThat(sent.get(1).getBot().getPrefilledVariables()).containsEntry("status", "Alert Closed");
        verifyNoInteractions(alertNotifier);
    }

    @Test
    @DisplayName("exactly one ButtonActionListener bean, so the webhook module can deliver taps")
    void exactlyOneListenerBean() {
        assertThat(context.getBeansOfType(ButtonActionListener.class))
                .hasSize(1)
                .containsValue(context.getBean(AlertButtonActionListener.class));
    }
}
