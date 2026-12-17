package com.insightzz.alertService.service.notify;

import com.insightzz.alertService.entity.ConveyorAlertEntity;
import com.insightzz.alertService.entity.DpcAlertEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * F18: on ZOTOC (the default) a missing bot_configuration row behaves exactly as before F18.
 * These tests were run against main (before the F18 change) and passed there unchanged.
 */
@SpringBootTest
class ProviderZotocNoBotRowTests extends ProviderSwitchTestSupport {

    @BeforeEach
    void noBotRows() {
        botConfigurationRepository.deleteAll();
    }

    @Test
    @DisplayName("DPC create, no bot row -> throws 'Failed to create DPC alert' (cause 'Bot Configuration Missing'), nothing saved, nothing sent")
    void dpcCreateFails() {
        assertThatThrownBy(() -> createDpc("Wheel Missing"))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Failed to create DPC alert")
                .hasRootCauseMessage("Bot Configuration Missing");

        assertThat(dpcAlertRepository.count()).isZero();
        assertThat(alertMasterRepository.count()).isZero();
        verifyNoInteractions(zoTokClient, alertNotifier);
    }

    @Test
    @DisplayName("DPC reminder, no bot row -> error logged, nothing sent, reminder time not stored")
    void dpcReminderSkipped() {
        DpcAlertEntity due = dpcDueForReminder();

        reminderScheduler.resendPendingDpcAlerts();

        assertThat(dpcAlertRepository.findByAlertId(due.getAlertId()).orElseThrow().getLastReminderSentAt())
                .isNull();
        verifyNoInteractions(zoTokClient, alertNotifier);
    }

    @Test
    @DisplayName("DPC Skip Defect, no bot row -> throws 'Bot Configuration Missing' after the action is stored")
    void dpcSkipFails() {
        DpcAlertEntity alert = detectedDpc("Wheel Missing");

        assertThatThrownBy(() -> alertService.action(press(alert.getAlertId(), "Skip Defect", "session-42")))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Bot Configuration Missing");

        assertThat(dpcAlertRepository.findByAlertId(alert.getAlertId()).orElseThrow().getStatus())
                .isEqualTo("ACTION_RECEIVED");
        verifyNoInteractions(zoTokClient, alertNotifier);
    }

    @Test
    @DisplayName("DPC ACK SUCCESS, no bot row -> throws 'Bot Configuration Missing' after the alert is completed")
    void dpcAckFails() {
        DpcAlertEntity alert = pressedDpc("Raise Alarm");

        assertThatThrownBy(() -> ackSuccess(alert.getAlertId()))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Bot Configuration Missing");

        assertThat(dpcAlertRepository.findByAlertId(alert.getAlertId()).orElseThrow().getStatus())
                .isEqualTo("ACTION_COMPLETED");
        verifyNoInteractions(zoTokClient, alertNotifier);
    }

    @Test
    @DisplayName("Conveyor create, no bot row -> throws 'Failed to create conveyor alert', nothing saved, nothing sent")
    void conveyorCreateFails() {
        assertThatThrownBy(this::createConveyor)
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Failed to create conveyor alert")
                .hasRootCauseMessage("Bot Configuration Missing");

        assertThat(conveyorAlertRepository.count()).isZero();
        assertThat(alertMasterRepository.count()).isZero();
        verifyNoInteractions(zoTokClient, alertNotifier);
    }

    @Test
    @DisplayName("Conveyor ACK SUCCESS, no bot row -> throws 'Bot Configuration Missing', completion rolled back")
    void conveyorAckFails() {
        ConveyorAlertEntity alert = pressedConveyor("Raise Alarm");

        assertThatThrownBy(() -> ackSuccess(alert.getAlertId()))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Bot Configuration Missing");

        assertThat(conveyorAlertRepository.findByAlertId(alert.getAlertId()).orElseThrow().getStatus())
                .isEqualTo("ACTION_RECEIVED");
        verifyNoInteractions(zoTokClient, alertNotifier);
    }
}
