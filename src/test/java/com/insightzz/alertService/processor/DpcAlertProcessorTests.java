package com.insightzz.alertService.processor;

import com.insightzz.alertService.client.ZoTokClient;
import com.insightzz.alertService.dto.*;
import com.insightzz.alertService.entity.AlertMasterEntity;
import com.insightzz.alertService.entity.BotConfigurationEntity;
import com.insightzz.alertService.entity.DpcAlertEntity;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.repository.AlertMasterRepository;
import com.insightzz.alertService.repository.BotConfigurationRepository;
import com.insightzz.alertService.repository.DpcAlertRepository;
import com.insightzz.alertService.service.AlertService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * DPC flow through AlertService -> DpcAlertProcessor against in-memory H2,
 * with Zotoc replaced by a mock. Documents today's behaviour (CONTRACTS 3.2-3.4).
 */
@SpringBootTest
class DpcAlertProcessorTests {

    private static final String PLANT = "UTCL-Baga";
    private static final String OTHER_PLANT = "Other-Plant";
    private static final String CHANNEL = "test-channel";
    private static final String BOT_CODE = "test-bot";

    @MockitoBean
    private ZoTokClient zoTokClient;

    @Autowired
    private AlertService alertService;

    @Autowired
    private AlertMasterRepository alertMasterRepository;

    @Autowired
    private DpcAlertRepository dpcAlertRepository;

    @Autowired
    private BotConfigurationRepository botConfigurationRepository;

    @BeforeEach
    void cleanDatabase() {
        dpcAlertRepository.deleteAll();
        alertMasterRepository.deleteAll();
        botConfigurationRepository.deleteAll();

        botConfigurationRepository.save(BotConfigurationEntity.builder()
                .product(ProductType.DPC)
                .projectLocation(PLANT)
                .plantName(PLANT)
                .channelId(CHANNEL)
                .botCode(BOT_CODE)
                .active(true)
                .build());
    }

    // ---------- helpers ----------

    /** Inserts alert_master + dpc_alert as createAlert does (status DETECTED, is_alert_sync=1). */
    private DpcAlertEntity detectedAlert(String plant) {
        String alertId = UUID.randomUUID().toString();
        alertMasterRepository.save(AlertMasterEntity.builder()
                .alertId(alertId)
                .product(ProductType.DPC)
                .projectLocation(plant)
                .status("DETECTED")
                .build());
        return dpcAlertRepository.save(DpcAlertEntity.builder()
                .alertId(alertId)
                .assetId("101")
                .plant(plant)
                .defectType("Wheel Missing")
                .defectSide("Left")
                .wheelCount(4)
                .defectImageUrl("http://example.invalid/img.jpg")
                .status("DETECTED")
                .isAlertSync(1)
                .build());
    }

    /** A row whose button was pressed and which waits for the plant (ACTION_RECEIVED, is_alert_sync=0). */
    private DpcAlertEntity pendingAlert(String plant, String action, LocalDateTime actionTime) {
        DpcAlertEntity e = detectedAlert(plant);
        e.setStatus("ACTION_RECEIVED");
        e.setIsAlertSync(0);
        e.setAction(action);
        e.setActionBy("session-" + e.getAlertId());
        e.setActionSenderName("Operator");
        e.setActionSenderPhone("919999999999");
        e.setActionTime(actionTime);
        return dpcAlertRepository.save(e);
    }

    private ActionRequest actionRequest(String alertId, String action, String session, String name, String phone) {
        ActionRequest r = new ActionRequest();
        r.setAlertId(alertId);
        r.setAssetId("101");
        r.setSessionId(session);
        r.setAction(action);
        r.setActionSender(new ActionSenderDTO(name, phone));
        return r;
    }

    private RaiseAlarmRequest ack(String alertId, String status, String feedback) {
        RaiseAlarmRequest r = new RaiseAlarmRequest();
        r.setAlertId(alertId);
        r.setLocation(PLANT);
        r.setStatus(status);
        r.setFeedback(feedback);
        return r;
    }

    private DpcAlertEntity reload(String alertId) {
        return dpcAlertRepository.findByAlertId(alertId).orElseThrow();
    }

    // ---------- 3.2 action ----------

    @Nested
    @DisplayName("action (CONTRACTS 3.2)")
    class Action {

        @Test
        @DisplayName("DETECTED + Raise Alarm -> ACTION_RECEIVED, is_alert_sync=0; a second action -> IGNORED")
        void raiseAlarmThenSecondActionIgnored() {
            DpcAlertEntity alert = detectedAlert(PLANT);

            ActionResponse first = alertService.action(
                    actionRequest(alert.getAlertId(), "Raise Alarm", "session-1", "Ravi", "919000000001"));

            assertThat(first.getStatus()).isEqualTo("SUCCESS");
            assertThat(first.getMessage()).isEqualTo("Action received successfully");
            assertThat(first.getProductType()).isEqualTo("DPC");
            assertThat(first.getAlertId()).isEqualTo(alert.getAlertId());
            assertThat(first.getActionSenderName()).isEqualTo("Ravi");
            assertThat(first.getActionTime()).isNotNull();

            DpcAlertEntity afterFirst = reload(alert.getAlertId());
            assertThat(afterFirst.getStatus()).isEqualTo("ACTION_RECEIVED");
            assertThat(afterFirst.getIsAlertSync()).isZero();
            assertThat(afterFirst.getAction()).isEqualTo("Raise Alarm");
            assertThat(afterFirst.getActionBy()).isEqualTo("session-1");
            assertThat(afterFirst.getActionSenderName()).isEqualTo("Ravi");
            assertThat(afterFirst.getActionSenderPhone()).isEqualTo("919000000001");
            assertThat(afterFirst.getActionTime()).isNotNull();

            // Raise Alarm sends no WhatsApp message (only Skip Defect does)
            verifyNoInteractions(zoTokClient);

            ActionResponse second = alertService.action(
                    actionRequest(alert.getAlertId(), "Skip Defect", "session-2", "Someone Else", "919000000002"));

            assertThat(second.getStatus()).isEqualTo("IGNORED");
            assertThat(second.getMessage()).isEqualTo("Action already processed");
            assertThat(second.getActionSenderName()).isEqualTo("Ravi");

            DpcAlertEntity afterSecond = reload(alert.getAlertId());
            assertThat(afterSecond.getStatus()).isEqualTo("ACTION_RECEIVED");
            assertThat(afterSecond.getIsAlertSync()).isZero();
            assertThat(afterSecond.getAction()).isEqualTo("Raise Alarm");
            assertThat(afterSecond.getActionBy()).isEqualTo("session-1");
            assertThat(afterSecond.getActionSenderName()).isEqualTo("Ravi");

            verifyNoInteractions(zoTokClient);
        }
    }

    // ---------- 3.3 pendingRaiseAlarm ----------

    @Nested
    @DisplayName("pendingRaiseAlarm (CONTRACTS 3.3)")
    class PendingRaiseAlarm {

        @Test
        @DisplayName("returns the oldest pending row of the plant")
        void returnsOldestPendingOfPlant() {
            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);

            pendingAlert(PLANT, "Skip Defect", now.minusMinutes(5));
            DpcAlertEntity oldest = pendingAlert(PLANT, "Raise Alarm", now.minusMinutes(10));
            pendingAlert(OTHER_PLANT, "Raise Alarm", now.minusMinutes(30)); // older, but another plant
            detectedAlert(PLANT);                                           // not pending (is_alert_sync=1)

            PendingRaiseAlarmResponse response = alertService.pendingRaiseAlarm(ProductType.DPC, PLANT);

            assertThat(response.getStatus()).isEqualTo("SUCCESS");
            assertThat(response.getProductType()).isEqualTo("DPC");
            assertThat(response.getAlertId()).isEqualTo(oldest.getAlertId());
            assertThat(response.getAssetId()).isEqualTo("101");
            assertThat(response.getAction()).isEqualTo("Raise Alarm");
            assertThat(response.getAction_sender_name()).isEqualTo("Operator");
            assertThat(response.getAction_time()).isEqualTo(now.minusMinutes(10));
        }

        @Test
        @DisplayName("none pending -> NO_DATA")
        void noneReturnsNoData() {
            detectedAlert(PLANT); // DETECTED, is_alert_sync=1: not pending
            pendingAlert(OTHER_PLANT, "Raise Alarm", LocalDateTime.now());

            PendingRaiseAlarmResponse response = alertService.pendingRaiseAlarm(ProductType.DPC, PLANT);

            assertThat(response.getStatus()).isEqualTo("NO_DATA");
            assertThat(response.getAlertId()).isNull();
            assertThat(response.getProductType()).isNull();
        }
    }

    // ---------- 3.4 raiseAlarm (ACK) ----------

    @Nested
    @DisplayName("raiseAlarm ACK (CONTRACTS 3.4)")
    class RaiseAlarm {

        @Test
        @DisplayName("SUCCESS -> ACTION_COMPLETED, is_alert_sync=1, Zotoc called for 'action completed' + 'alert closed'")
        void successCompletesAndSendsFollowUps() {
            DpcAlertEntity alert = pendingAlert(PLANT, "Raise Alarm", LocalDateTime.now().minusMinutes(1));

            RaiseAlarmResponse response = alertService.raiseAlarm(ack(alert.getAlertId(), "SUCCESS", "hooter on"));

            assertThat(response.getStatus()).isEqualTo("SUCCESS");
            assertThat(response.getProductType()).isEqualTo("DPC");
            assertThat(response.getAlertId()).isEqualTo(alert.getAlertId());
            assertThat(response.getFeedback()).isEqualTo("hooter on");

            DpcAlertEntity after = reload(alert.getAlertId());
            assertThat(after.getStatus()).isEqualTo("ACTION_COMPLETED");
            assertThat(after.getIsAlertSync()).isEqualTo(1);
            assertThat(after.getFeedback()).isEqualTo("hooter on");
            assertThat(after.getCompletedTime()).isNotNull();

            ArgumentCaptor<ZoTokMessageRequest> sent = ArgumentCaptor.forClass(ZoTokMessageRequest.class);
            verify(zoTokClient, times(2)).sendMessage(sent.capture());
            List<ZoTokMessageRequest> messages = sent.getAllValues();

            assertThat(messages).allSatisfy(m -> {
                assertThat(m.getChannelId()).isEqualTo(CHANNEL);
                assertThat(m.getSessionId()).isEqualTo(alert.getActionBy()); // reply goes to the presser
                assertThat(m.getBot().getCode()).isEqualTo(BOT_CODE);
                assertThat(m.getBot().getPrefilledVariables())
                        .containsEntry("alert_id", alert.getAlertId())
                        .containsEntry("PRODUCT_TYPE", "DPC")
                        .containsEntry("action", "Raise Alarm");
            });
            assertThat(messages.get(0).getBot().getPrefilledVariables())
                    .containsEntry("status", "Raise Alarm Complete");
            assertThat(messages.get(1).getBot().getPrefilledVariables())
                    .containsEntry("status", "Alert Closed");

            // The plant has nothing left to do
            assertThat(alertService.pendingRaiseAlarm(ProductType.DPC, PLANT).getStatus()).isEqualTo("NO_DATA");

            // A repeat ACK answers SUCCESS again and sends nothing more
            RaiseAlarmResponse repeat = alertService.raiseAlarm(ack(alert.getAlertId(), "SUCCESS", "again"));
            assertThat(repeat.getStatus()).isEqualTo("SUCCESS");
            assertThat(repeat.getFeedback()).isEqualTo("hooter on");
            verifyNoMoreInteractions(zoTokClient);
        }

        @Test
        @DisplayName("FAILURE -> answer FAILURE and nothing changes (today's behaviour; F6/D-008 will change it)")
        void failureChangesNothing() {
            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
            DpcAlertEntity failed = pendingAlert(PLANT, "Raise Alarm", now.minusMinutes(10));
            DpcAlertEntity later = pendingAlert(PLANT, "Skip Defect", now.minusMinutes(1));

            RaiseAlarmResponse response = alertService.raiseAlarm(ack(failed.getAlertId(), "FAILURE", "hooter offline"));

            assertThat(response.getStatus()).isEqualTo("FAILURE");
            assertThat(response.getProductType()).isEqualTo("DPC");
            assertThat(response.getAlertId()).isNull();

            DpcAlertEntity after = reload(failed.getAlertId());
            assertThat(after.getStatus()).isEqualTo("ACTION_RECEIVED");
            assertThat(after.getIsAlertSync()).isZero();
            assertThat(after.getFeedback()).isNull();
            assertThat(after.getCompletedTime()).isNull();

            verifyNoInteractions(zoTokClient);

            // The failed action stays pending and blocks the later one (Nov 2026 blockage)
            PendingRaiseAlarmResponse pending = alertService.pendingRaiseAlarm(ProductType.DPC, PLANT);
            assertThat(pending.getAlertId()).isEqualTo(failed.getAlertId());
            assertThat(pending.getAlertId()).isNotEqualTo(later.getAlertId());
        }
    }

    @Test
    @DisplayName("no test ever reaches the real Zotoc client")
    void zotokIsMock() {
        assertThat(mockingDetails(zoTokClient).isMock()).isTrue();
        verify(zoTokClient, never()).sendMessage(any());
    }
}
