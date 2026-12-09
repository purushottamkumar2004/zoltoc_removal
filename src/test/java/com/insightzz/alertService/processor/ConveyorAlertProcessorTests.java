package com.insightzz.alertService.processor;

import com.insightzz.alertService.client.ZoTokClient;
import com.insightzz.alertService.dto.*;
import com.insightzz.alertService.entity.AlertMasterEntity;
import com.insightzz.alertService.entity.BotConfigurationEntity;
import com.insightzz.alertService.entity.ConveyorAlertEntity;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.repository.AlertMasterRepository;
import com.insightzz.alertService.repository.BotConfigurationRepository;
import com.insightzz.alertService.repository.ConveyorAlertRepository;
import com.insightzz.alertService.service.AlertService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * Conveyor ACK (CONTRACTS 3.4 as changed by F6 / D-008) against in-memory H2, Zotoc mocked.
 * conveyor_alert has no feedback column, so a failed ACK's feedback is logged, not stored.
 */
@SpringBootTest
class ConveyorAlertProcessorTests {

    private static final String PLANT = "UTCL-Dhar";
    private static final String CHANNEL = "conveyor-channel";
    private static final String BOT_CODE = "conveyor-bot";

    @MockitoBean
    private ZoTokClient zoTokClient;

    @Autowired
    private AlertService alertService;

    @Autowired
    private AlertMasterRepository alertMasterRepository;

    @Autowired
    private ConveyorAlertRepository conveyorAlertRepository;

    @Autowired
    private BotConfigurationRepository botConfigurationRepository;

    @BeforeEach
    void cleanDatabase() {
        conveyorAlertRepository.deleteAll();
        alertMasterRepository.deleteAll();
        botConfigurationRepository.deleteAll();

        botConfigurationRepository.save(BotConfigurationEntity.builder()
                .product(ProductType.CONVEYOR)
                .projectLocation(PLANT)
                .plantName(PLANT)
                .channelId(CHANNEL)
                .botCode(BOT_CODE)
                .active(true)
                .build());
    }

    // ---------- helpers ----------

    private ConveyorAlertEntity detectedAlert() {
        String alertId = UUID.randomUUID().toString();
        alertMasterRepository.save(AlertMasterEntity.builder()
                .alertId(alertId)
                .product(ProductType.CONVEYOR)
                .projectLocation(PLANT)
                .status("DETECTED")
                .build());
        return conveyorAlertRepository.save(ConveyorAlertEntity.builder()
                .alertId(alertId)
                .assetId("201")
                .plant(PLANT)
                .defectType("Belt Tear")
                .defectSize("Large")
                .defectSide("Top")
                .defectImageUrl("http://example.invalid/belt.jpg")
                .status("DETECTED")
                .isAlertSync(1)
                .build());
    }

    private ConveyorAlertEntity pendingAlert(String action, LocalDateTime actionTime) {
        ConveyorAlertEntity e = detectedAlert();
        e.setStatus("ACTION_RECEIVED");
        e.setIsAlertSync(0);
        e.setAction(action);
        e.setActionBy("session-" + e.getAlertId());
        e.setActionSenderName("Operator");
        e.setActionSenderPhone("919999999998");
        e.setActionTime(actionTime);
        return conveyorAlertRepository.save(e);
    }

    private RaiseAlarmRequest ack(String alertId, String status, String feedback) {
        RaiseAlarmRequest r = new RaiseAlarmRequest();
        r.setAlertId(alertId);
        r.setLocation(PLANT);
        r.setStatus(status);
        r.setFeedback(feedback);
        return r;
    }

    private ConveyorAlertEntity reload(String alertId) {
        return conveyorAlertRepository.findByAlertId(alertId).orElseThrow();
    }

    private void assertUnchangedPending(ConveyorAlertEntity alert) {
        ConveyorAlertEntity after = reload(alert.getAlertId());
        assertThat(after.getStatus()).isEqualTo("ACTION_RECEIVED");
        assertThat(after.getIsAlertSync()).isZero();
        assertThat(after.getCompletedTime()).isNull();
        assertThat(alertService.pendingRaiseAlarm(ProductType.CONVEYOR, PLANT).getAlertId())
                .isEqualTo(alert.getAlertId());
    }

    // ---------- tests ----------

    @Test
    @DisplayName("F6: FAILURE -> ACTION_FAILED, is_alert_sync=1, no message; pendingRaiseAlarm returns the next action")
    void failureClosesTheActionAndUnblocksThePlant() {
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        ConveyorAlertEntity failed = pendingAlert("Raise Alarm", now.minusMinutes(10));
        ConveyorAlertEntity later = pendingAlert("Raise Alarm", now.minusMinutes(1));

        assertThat(alertService.pendingRaiseAlarm(ProductType.CONVEYOR, PLANT).getAlertId())
                .isEqualTo(failed.getAlertId());

        RaiseAlarmResponse response = alertService.raiseAlarm(ack(failed.getAlertId(), "FAILURE", "hooter offline"));

        assertThat(response.getStatus()).isEqualTo("FAILURE");
        assertThat(response.getProductType()).isEqualTo("CONVEYOR");
        assertThat(response.getAlertId()).isNull();
        assertThat(response.getFeedback()).isNull();

        ConveyorAlertEntity after = reload(failed.getAlertId());
        assertThat(after.getStatus()).isEqualTo("ACTION_FAILED");
        assertThat(after.getIsAlertSync()).isEqualTo(1);
        assertThat(after.getCompletedTime()).isNotNull();
        assertThat(after.getAction()).isEqualTo("Raise Alarm");

        verifyNoInteractions(zoTokClient);

        PendingRaiseAlarmResponse pending = alertService.pendingRaiseAlarm(ProductType.CONVEYOR, PLANT);
        assertThat(pending.getStatus()).isEqualTo("SUCCESS");
        assertThat(pending.getAlertId()).isEqualTo(later.getAlertId());
    }

    @Test
    @DisplayName("F6 edge: alertId or status missing -> FAILURE, nothing changes, no exception")
    void missingAlertIdOrStatusChangesNothing() {
        ConveyorAlertEntity alert = pendingAlert("Raise Alarm", LocalDateTime.now().minusMinutes(1));

        assertThat(alertService.raiseAlarm(ack(null, "FAILURE", "x")).getStatus()).isEqualTo("FAILURE");

        RaiseAlarmResponse noStatus = alertService.raiseAlarm(ack(alert.getAlertId(), null, "x"));
        assertThat(noStatus.getStatus()).isEqualTo("FAILURE");
        assertThat(noStatus.getProductType()).isEqualTo("CONVEYOR");

        assertUnchangedPending(alert);
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("F6 edge: unknown alertId -> FAILURE, nothing changes, no exception")
    void unknownAlertIdChangesNothing() {
        ConveyorAlertEntity alert = pendingAlert("Raise Alarm", LocalDateTime.now().minusMinutes(1));

        assertThat(alertService.raiseAlarm(ack("no-such-alert", "FAILURE", "x")).getStatus()).isEqualTo("FAILURE");

        assertUnchangedPending(alert);
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("F6 edge: repeat FAILURE for an ACTION_FAILED alert -> FAILURE, no change")
    void repeatFailureChangesNothing() {
        ConveyorAlertEntity alert = pendingAlert("Raise Alarm", LocalDateTime.now().minusMinutes(1));
        alertService.raiseAlarm(ack(alert.getAlertId(), "FAILURE", "first"));
        LocalDateTime firstCompleted = reload(alert.getAlertId()).getCompletedTime();

        RaiseAlarmResponse repeat = alertService.raiseAlarm(ack(alert.getAlertId(), "FAILURE", "second"));

        assertThat(repeat.getStatus()).isEqualTo("FAILURE");
        ConveyorAlertEntity after = reload(alert.getAlertId());
        assertThat(after.getStatus()).isEqualTo("ACTION_FAILED");
        assertThat(after.getIsAlertSync()).isEqualTo(1);
        assertThat(after.getCompletedTime()).isEqualTo(firstCompleted);
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("F6 edge: a later SUCCESS for an ACTION_FAILED alert completes it like a normal SUCCESS")
    void successAfterFailureCompletes() {
        ConveyorAlertEntity alert = pendingAlert("Raise Alarm", LocalDateTime.now().minusMinutes(1));
        alertService.raiseAlarm(ack(alert.getAlertId(), "FAILURE", "hooter offline"));

        RaiseAlarmResponse response = alertService.raiseAlarm(ack(alert.getAlertId(), "SUCCESS", "retried"));

        assertThat(response.getStatus()).isEqualTo("SUCCESS");
        assertThat(response.getProductType()).isEqualTo("CONVEYOR");
        assertThat(response.getAlertId()).isEqualTo(alert.getAlertId());

        ConveyorAlertEntity after = reload(alert.getAlertId());
        assertThat(after.getStatus()).isEqualTo("ACTION_COMPLETED");
        assertThat(after.getIsAlertSync()).isEqualTo(1);

        ArgumentCaptor<ZoTokMessageRequest> sent = ArgumentCaptor.forClass(ZoTokMessageRequest.class);
        verify(zoTokClient, times(2)).sendMessage(sent.capture());
        assertThat(sent.getAllValues().get(0).getBot().getPrefilledVariables())
                .containsEntry("status", "Action Completed");
        assertThat(sent.getAllValues().get(1).getBot().getPrefilledVariables())
                .containsEntry("status", "Alert Closed");
    }

    @Test
    @DisplayName("F6 edge: FAILURE for a DETECTED alert -> FAILURE, no change")
    void failureForDetectedChangesNothing() {
        ConveyorAlertEntity detected = detectedAlert();

        assertThat(alertService.raiseAlarm(ack(detected.getAlertId(), "FAILURE", "x")).getStatus()).isEqualTo("FAILURE");

        ConveyorAlertEntity after = reload(detected.getAlertId());
        assertThat(after.getStatus()).isEqualTo("DETECTED");
        assertThat(after.getIsAlertSync()).isEqualTo(1);
        assertThat(after.getCompletedTime()).isNull();
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("F6 step 5: a button press on an ACTION_FAILED alert is IGNORED; status endpoint reports ACTION_FAILED")
    void otherReadersOfStatus() {
        ConveyorAlertEntity alert = pendingAlert("Raise Alarm", LocalDateTime.now().minusMinutes(1));
        alertService.raiseAlarm(ack(alert.getAlertId(), "FAILURE", "x"));

        ActionRequest press = new ActionRequest();
        press.setAlertId(alert.getAlertId());
        press.setAssetId("201");
        press.setSessionId("session-y");
        press.setAction("Raise Alarm");
        press.setActionSender(new ActionSenderDTO("Other", "919000000004"));
        assertThat(alertService.action(press).getStatus()).isEqualTo("IGNORED");

        ActionStatusRequest statusRequest = new ActionStatusRequest();
        statusRequest.setAlertId(alert.getAlertId());
        statusRequest.setAssetId("201");
        assertThat(alertService.status(statusRequest).getStatus()).isEqualTo("ACTION_FAILED");

        verifyNoInteractions(zoTokClient);
    }
}
