package com.insightzz.alertService.processor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.insightzz.alertService.client.ZoTokClient;
import com.insightzz.alertService.dto.*;
import com.insightzz.alertService.entity.AlertMasterEntity;
import com.insightzz.alertService.entity.BotConfigurationEntity;
import com.insightzz.alertService.entity.DpcAlertEntity;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.repository.AlertMasterRepository;
import com.insightzz.alertService.repository.BotConfigurationRepository;
import com.insightzz.alertService.repository.DpcAlertRepository;
import com.insightzz.alertService.scheduler.DpcAlertReminderScheduler;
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
 * with Zotoc replaced by a mock. Documents the behaviour of CONTRACTS 3.2-3.4 (3.4 as changed by F6 / D-008).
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

    @Autowired
    private ObjectMapper objectMapper;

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
        @DisplayName("F6: FAILURE -> ACTION_FAILED, is_alert_sync=1, feedback stored, no message; next action unblocked")
        void failureClosesTheActionAndUnblocksThePlant() {
            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
            DpcAlertEntity failed = pendingAlert(PLANT, "Raise Alarm", now.minusMinutes(10));
            DpcAlertEntity later = pendingAlert(PLANT, "Skip Defect", now.minusMinutes(1));

            // Before the ACK the failed action is the one the plant gets
            assertThat(alertService.pendingRaiseAlarm(ProductType.DPC, PLANT).getAlertId())
                    .isEqualTo(failed.getAlertId());

            RaiseAlarmResponse response = alertService.raiseAlarm(ack(failed.getAlertId(), "FAILURE", "hooter offline"));

            // Plant-facing answer unchanged (CONTRACTS 11)
            assertThat(response.getStatus()).isEqualTo("FAILURE");
            assertThat(response.getProductType()).isEqualTo("DPC");
            assertThat(response.getAlertId()).isNull();
            assertThat(response.getFeedback()).isNull();

            DpcAlertEntity after = reload(failed.getAlertId());
            assertThat(after.getStatus()).isEqualTo("ACTION_FAILED");
            assertThat(after.getIsAlertSync()).isEqualTo(1);
            assertThat(after.getFeedback()).isEqualTo("hooter offline");
            assertThat(after.getCompletedTime()).isNotNull();
            assertThat(after.getAction()).isEqualTo("Raise Alarm"); // action and presser kept
            assertThat(after.getActionBy()).isEqualTo(failed.getActionBy());

            verifyNoInteractions(zoTokClient); // no follow-up message for a failed ACK

            // The blockage test: the plant now gets the NEXT pending action
            PendingRaiseAlarmResponse pending = alertService.pendingRaiseAlarm(ProductType.DPC, PLANT);
            assertThat(pending.getStatus()).isEqualTo("SUCCESS");
            assertThat(pending.getAlertId()).isEqualTo(later.getAlertId());

            // ... and after that one is ACKed there is nothing left
            alertService.raiseAlarm(ack(later.getAlertId(), "SUCCESS", "done"));
            assertThat(alertService.pendingRaiseAlarm(ProductType.DPC, PLANT).getStatus()).isEqualTo("NO_DATA");
        }

        @Test
        @DisplayName("F6: empty or missing feedback -> the ACK status is stored as feedback")
        void emptyFeedbackStoresAckStatus() {
            DpcAlertEntity a = pendingAlert(PLANT, "Raise Alarm", LocalDateTime.now().minusMinutes(3));
            DpcAlertEntity b = pendingAlert(PLANT, "Raise Alarm", LocalDateTime.now().minusMinutes(2));

            assertThat(alertService.raiseAlarm(ack(a.getAlertId(), "FAILURE", "  ")).getStatus()).isEqualTo("FAILURE");
            assertThat(alertService.raiseAlarm(ack(b.getAlertId(), "TIMEOUT", null)).getStatus()).isEqualTo("FAILURE");

            assertThat(reload(a.getAlertId()).getFeedback()).isEqualTo("FAILURE");
            assertThat(reload(a.getAlertId()).getStatus()).isEqualTo("ACTION_FAILED");
            assertThat(reload(b.getAlertId()).getFeedback()).isEqualTo("TIMEOUT");
            assertThat(reload(b.getAlertId()).getStatus()).isEqualTo("ACTION_FAILED");
            verifyNoInteractions(zoTokClient);
        }

        @Test
        @DisplayName("F6 edge: alertId or status missing -> FAILURE, nothing changes, no exception")
        void missingAlertIdOrStatusChangesNothing() {
            DpcAlertEntity alert = pendingAlert(PLANT, "Raise Alarm", LocalDateTime.now().minusMinutes(1));

            RaiseAlarmResponse noId = alertService.raiseAlarm(ack(null, "FAILURE", "x"));
            assertThat(noId.getStatus()).isEqualTo("FAILURE");

            RaiseAlarmResponse noStatus = alertService.raiseAlarm(ack(alert.getAlertId(), null, "x"));
            assertThat(noStatus.getStatus()).isEqualTo("FAILURE");
            assertThat(noStatus.getProductType()).isEqualTo("DPC");

            RaiseAlarmResponse blankStatus = alertService.raiseAlarm(ack(alert.getAlertId(), " ", "x"));
            assertThat(blankStatus.getStatus()).isEqualTo("FAILURE");

            assertUnchangedPending(alert);
            verifyNoInteractions(zoTokClient);
        }

        @Test
        @DisplayName("F6 edge: unknown alertId -> FAILURE, nothing changes, no exception")
        void unknownAlertIdChangesNothing() {
            DpcAlertEntity alert = pendingAlert(PLANT, "Raise Alarm", LocalDateTime.now().minusMinutes(1));

            RaiseAlarmResponse failure = alertService.raiseAlarm(ack("no-such-alert", "FAILURE", "x"));
            assertThat(failure.getStatus()).isEqualTo("FAILURE");
            assertThat(failure.getAlertId()).isNull();

            RaiseAlarmResponse success = alertService.raiseAlarm(ack("no-such-alert", "SUCCESS", "x"));
            assertThat(success.getStatus()).isEqualTo("FAILURE");

            assertUnchangedPending(alert);
            verifyNoInteractions(zoTokClient);
        }

        @Test
        @DisplayName("F6 edge: repeat FAILURE for an ACTION_FAILED alert -> FAILURE, no change")
        void repeatFailureChangesNothing() {
            DpcAlertEntity alert = pendingAlert(PLANT, "Raise Alarm", LocalDateTime.now().minusMinutes(1));
            alertService.raiseAlarm(ack(alert.getAlertId(), "FAILURE", "first"));
            DpcAlertEntity afterFirst = reload(alert.getAlertId());

            RaiseAlarmResponse repeat = alertService.raiseAlarm(ack(alert.getAlertId(), "FAILURE", "second"));

            assertThat(repeat.getStatus()).isEqualTo("FAILURE");
            assertThat(repeat.getProductType()).isEqualTo("DPC");
            DpcAlertEntity afterRepeat = reload(alert.getAlertId());
            assertThat(afterRepeat.getStatus()).isEqualTo("ACTION_FAILED");
            assertThat(afterRepeat.getIsAlertSync()).isEqualTo(1);
            assertThat(afterRepeat.getFeedback()).isEqualTo("first");
            assertThat(afterRepeat.getCompletedTime()).isEqualTo(afterFirst.getCompletedTime());
            verifyNoInteractions(zoTokClient);
        }

        @Test
        @DisplayName("F6 edge: a later SUCCESS for an ACTION_FAILED alert completes it like a normal SUCCESS")
        void successAfterFailureCompletes() {
            DpcAlertEntity alert = pendingAlert(PLANT, "Raise Alarm", LocalDateTime.now().minusMinutes(1));
            alertService.raiseAlarm(ack(alert.getAlertId(), "FAILURE", "hooter offline"));

            RaiseAlarmResponse response = alertService.raiseAlarm(ack(alert.getAlertId(), "SUCCESS", "retried, hooter on"));

            assertThat(response.getStatus()).isEqualTo("SUCCESS");
            assertThat(response.getProductType()).isEqualTo("DPC");
            assertThat(response.getAlertId()).isEqualTo(alert.getAlertId());
            assertThat(response.getFeedback()).isEqualTo("retried, hooter on");

            DpcAlertEntity after = reload(alert.getAlertId());
            assertThat(after.getStatus()).isEqualTo("ACTION_COMPLETED");
            assertThat(after.getIsAlertSync()).isEqualTo(1);
            assertThat(after.getFeedback()).isEqualTo("retried, hooter on");

            ArgumentCaptor<ZoTokMessageRequest> sent = ArgumentCaptor.forClass(ZoTokMessageRequest.class);
            verify(zoTokClient, times(2)).sendMessage(sent.capture());
            assertThat(sent.getAllValues().get(0).getBot().getPrefilledVariables())
                    .containsEntry("status", "Raise Alarm Complete");
            assertThat(sent.getAllValues().get(1).getBot().getPrefilledVariables())
                    .containsEntry("status", "Alert Closed");
        }

        @Test
        @DisplayName("F6 edge: FAILURE for a DETECTED or ACTION_COMPLETED alert -> FAILURE, no change")
        void failureForOtherStatusesChangesNothing() {
            DpcAlertEntity detected = detectedAlert(PLANT);
            DpcAlertEntity completed = pendingAlert(PLANT, "Raise Alarm", LocalDateTime.now().minusMinutes(1));
            alertService.raiseAlarm(ack(completed.getAlertId(), "SUCCESS", "ok"));
            clearInvocations(zoTokClient);

            assertThat(alertService.raiseAlarm(ack(detected.getAlertId(), "FAILURE", "x")).getStatus()).isEqualTo("FAILURE");
            assertThat(alertService.raiseAlarm(ack(completed.getAlertId(), "FAILURE", "x")).getStatus()).isEqualTo("FAILURE");

            DpcAlertEntity d = reload(detected.getAlertId());
            assertThat(d.getStatus()).isEqualTo("DETECTED");
            assertThat(d.getIsAlertSync()).isEqualTo(1);
            assertThat(d.getFeedback()).isNull();
            assertThat(d.getCompletedTime()).isNull();

            DpcAlertEntity c = reload(completed.getAlertId());
            assertThat(c.getStatus()).isEqualTo("ACTION_COMPLETED");
            assertThat(c.getFeedback()).isEqualTo("ok");
            verifyNoInteractions(zoTokClient);
        }

        private void assertUnchangedPending(DpcAlertEntity alert) {
            DpcAlertEntity after = reload(alert.getAlertId());
            assertThat(after.getStatus()).isEqualTo("ACTION_RECEIVED");
            assertThat(after.getIsAlertSync()).isZero();
            assertThat(after.getFeedback()).isNull();
            assertThat(after.getCompletedTime()).isNull();
            assertThat(alertService.pendingRaiseAlarm(ProductType.DPC, PLANT).getAlertId())
                    .isEqualTo(alert.getAlertId());
        }
    }

    // ---------- F6 step 5: ACTION_FAILED must not change other readers of status ----------

    @Nested
    @DisplayName("ACTION_FAILED seen by other status readers (F6)")
    class ActionFailedReaders {

        @Autowired
        private DpcAlertReminderScheduler reminderScheduler;

        private DpcAlertEntity failedAlert(String action, LocalDateTime actionTime) {
            DpcAlertEntity e = pendingAlert(PLANT, action, actionTime);
            alertService.raiseAlarm(ack(e.getAlertId(), "FAILURE", "plant error"));
            return reload(e.getAlertId());
        }

        @Test
        @DisplayName("a button press on an ACTION_FAILED alert is IGNORED (as for ACTION_RECEIVED)")
        void actionIgnored() {
            DpcAlertEntity failed = failedAlert("Raise Alarm", LocalDateTime.now().minusMinutes(1));

            ActionResponse r = alertService.action(
                    actionRequest(failed.getAlertId(), "Raise Alarm", "session-x", "Other", "919000000003"));

            assertThat(r.getStatus()).isEqualTo("IGNORED");
            assertThat(reload(failed.getAlertId()).getStatus()).isEqualTo("ACTION_FAILED");
            verifyNoInteractions(zoTokClient);
        }

        @Test
        @DisplayName("the 4-hour reminder skips ACTION_FAILED alerts (only DETECTED is reminded)")
        void noReminderForFailed() {
            DpcAlertEntity failed = failedAlert("Raise Alarm", LocalDateTime.now().minusHours(5));
            failed.setCreatedAt(LocalDateTime.now().minusHours(5));
            dpcAlertRepository.save(failed);

            reminderScheduler.resendPendingDpcAlerts();

            verifyNoInteractions(zoTokClient);
            assertThat(reload(failed.getAlertId()).getLastReminderSentAt()).isNull();
        }

        @Test
        @DisplayName("a Skip Defect whose ACK failed still triggers the re-alert, as it did while ACTION_RECEIVED")
        void skipLookupUnchanged() {
            // Older than the default 3-day cutoff (F12; was 10 minutes with the old 5-minute testing cutoff).
            failedAlert("Skip Defect", LocalDateTime.now().minusDays(4));

            CreateAlertRequest r = new CreateAlertRequest();
            r.setProduct(ProductType.DPC);
            r.setProjectLocation(PLANT);
            r.setPayload(objectMapper.valueToTree(DpcAlertRequest.builder()
                    .assetId(101).plant(PLANT).defectType("Wheel Missing").defectSide("Left").wheelCount(4)
                    .defectImageUrl("http://example.invalid/img.jpg").createDateTime("2026-12-09 10:15:00").build()));
            alertService.createAlert(r);

            ArgumentCaptor<ZoTokMessageRequest> sent = ArgumentCaptor.forClass(ZoTokMessageRequest.class);
            verify(zoTokClient).sendMessage(sent.capture());
            assertThat(sent.getValue().getBot().getPrefilledVariables()).containsEntry("skipDefect", true);
        }
    }

    @Test
    @DisplayName("no test ever reaches the real Zotoc client")
    void zotokIsMock() {
        assertThat(mockingDetails(zoTokClient).isMock()).isTrue();
        verify(zoTokClient, never()).sendMessage(any());
    }
}
