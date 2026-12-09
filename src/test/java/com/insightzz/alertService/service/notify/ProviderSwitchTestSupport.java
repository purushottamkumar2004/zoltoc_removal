package com.insightzz.alertService.service.notify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.insightzz.alertService.client.ZoTokClient;
import com.insightzz.alertService.dto.*;
import com.insightzz.alertService.entity.AlertMasterEntity;
import com.insightzz.alertService.entity.BotConfigurationEntity;
import com.insightzz.alertService.entity.ConveyorAlertEntity;
import com.insightzz.alertService.entity.DpcAlertEntity;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.repository.AlertMasterRepository;
import com.insightzz.alertService.repository.BotConfigurationRepository;
import com.insightzz.alertService.repository.ConveyorAlertRepository;
import com.insightzz.alertService.repository.DpcAlertRepository;
import com.insightzz.alertService.scheduler.DpcAlertReminderScheduler;
import com.insightzz.alertService.service.AlertService;
import com.insightzz.alertService.whatsapp.api.AlertNotifier;
import com.insightzz.alertService.whatsapp.api.Notification;
import com.insightzz.alertService.whatsapp.api.SendResult;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Shared fixtures for the F5 provider-switch tests: in-memory H2, Zotoc and the Meta notifier both mocked.
 * One DPC site (UTCL-Baga) and one conveyor site (UTCL-Dhar), each with its bot_configuration row
 * (plant = project location, as at the live sites).
 */
abstract class ProviderSwitchTestSupport {

    static final String DPC_SITE = "UTCL-Baga";
    static final String CONVEYOR_SITE = "UTCL-Dhar";
    static final String DPC_CHANNEL = "dpc-channel";
    static final String DPC_BOT = "dpc-bot";
    static final String CONVEYOR_CHANNEL = "conveyor-channel";
    static final String CONVEYOR_BOT = "conveyor-bot";
    static final String IMAGE = "https://example.invalid/defect.jpg";
    static final String PRESSER_NAME = "Ravi";
    static final String PRESSER_PHONE = "919000000001";

    @MockitoBean
    ZoTokClient zoTokClient;

    @MockitoBean
    AlertNotifier alertNotifier;

    @Autowired
    AlertService alertService;

    @Autowired
    AlertMasterRepository alertMasterRepository;

    @Autowired
    DpcAlertRepository dpcAlertRepository;

    @Autowired
    ConveyorAlertRepository conveyorAlertRepository;

    @Autowired
    BotConfigurationRepository botConfigurationRepository;

    @Autowired
    DpcAlertReminderScheduler reminderScheduler;

    @Autowired
    ObjectMapper objectMapper;

    @BeforeEach
    void resetDatabaseAndMocks() {
        dpcAlertRepository.deleteAll();
        conveyorAlertRepository.deleteAll();
        alertMasterRepository.deleteAll();
        botConfigurationRepository.deleteAll();

        botConfigurationRepository.save(BotConfigurationEntity.builder()
                .product(ProductType.DPC).projectLocation(DPC_SITE).plantName(DPC_SITE)
                .channelId(DPC_CHANNEL).botCode(DPC_BOT).active(true).build());
        botConfigurationRepository.save(BotConfigurationEntity.builder()
                .product(ProductType.CONVEYOR).projectLocation(CONVEYOR_SITE).plantName(CONVEYOR_SITE)
                .channelId(CONVEYOR_CHANNEL).botCode(CONVEYOR_BOT).active(true).build());

        when(alertNotifier.send(any())).thenReturn(SendResult.success(List.of("wamid.TEST")));
    }

    // ---------- DPC ----------

    /** POST /internal/create for DPC (CONTRACTS 3.1). */
    CreateAlertResponse createDpc(String defectType) {
        CreateAlertRequest r = new CreateAlertRequest();
        r.setProduct(ProductType.DPC);
        r.setProjectLocation(DPC_SITE);
        r.setPayload(objectMapper.valueToTree(DpcAlertRequest.builder()
                .assetId(101).plant(DPC_SITE).defectType(defectType).defectSide("Left").wheelCount(4)
                .defectImageUrl(IMAGE).createDateTime("2026-12-09 10:15:00").build()));
        return alertService.createAlert(r);
    }

    /**
     * An older alert of the same defect that someone skipped 4 days ago: older than the default
     * alerts.dpc.skip-realert-after (3 days), so it triggers a re-alert (F12; was 10 minutes with the old
     * 5-minute testing cutoff).
     */
    DpcAlertEntity skippedDpc(String defectType) {
        return skippedDpc(defectType, DPC_SITE, LocalDateTime.now().minusDays(4));
    }

    /** A "Skip Defect" press on an older alert of the same defect (side Left, wheel 4) at the given plant. */
    DpcAlertEntity skippedDpc(String defectType, String plant, LocalDateTime skippedAt) {
        DpcAlertEntity e = detectedDpc(defectType, plant);
        e.setStatus("ACTION_COMPLETED");
        e.setAction("Skip Defect");
        e.setActionBy("old-session");
        e.setActionSenderName("Skipper");
        e.setActionSenderPhone("919000000009");
        e.setActionTime(skippedAt);
        return dpcAlertRepository.save(e);
    }

    DpcAlertEntity detectedDpc(String defectType) {
        return detectedDpc(defectType, DPC_SITE);
    }

    DpcAlertEntity detectedDpc(String defectType, String plant) {
        String alertId = UUID.randomUUID().toString();
        alertMasterRepository.save(AlertMasterEntity.builder()
                .alertId(alertId).product(ProductType.DPC).projectLocation(plant).status("DETECTED").build());
        return dpcAlertRepository.save(DpcAlertEntity.builder()
                .alertId(alertId).assetId("101").plant(plant).defectType(defectType).defectSide("Left")
                .wheelCount(4).defectImageUrl(IMAGE).status("DETECTED").isAlertSync(1).build());
    }

    /** A DETECTED DPC alert created 5 hours ago, never reminded: due for the 4-hour reminder. */
    DpcAlertEntity dpcDueForReminder() {
        DpcAlertEntity e = detectedDpc("Wheel Missing");
        e.setCreatedAt(LocalDateTime.now().minusHours(5));
        return dpcAlertRepository.save(e);
    }

    /** A DPC alert whose button was pressed and which waits for the plant ACK. */
    DpcAlertEntity pressedDpc(String action) {
        DpcAlertEntity e = detectedDpc("Wheel Missing");
        e.setStatus("ACTION_RECEIVED");
        e.setIsAlertSync(0);
        e.setAction(action);
        e.setActionBy("session-" + e.getAlertId());
        e.setActionSenderName(PRESSER_NAME);
        e.setActionSenderPhone(PRESSER_PHONE);
        e.setActionTime(LocalDateTime.now().minusMinutes(1));
        return dpcAlertRepository.save(e);
    }

    // ---------- conveyor ----------

    CreateAlertResponse createConveyor() {
        CreateAlertRequest r = new CreateAlertRequest();
        r.setProduct(ProductType.CONVEYOR);
        r.setProjectLocation(CONVEYOR_SITE);
        r.setPayload(objectMapper.valueToTree(ConveyorAlertRequest.builder()
                .assetId(202).plant(CONVEYOR_SITE).defectType("Belt Tear").defectSize("12mm").defectSide("Right")
                .defectReason("Edge damage").defectImageUrl(IMAGE).createDateTime("2026-12-09 10:20:00").build()));
        return alertService.createAlert(r);
    }

    ConveyorAlertEntity pressedConveyor(String action) {
        String alertId = UUID.randomUUID().toString();
        alertMasterRepository.save(AlertMasterEntity.builder()
                .alertId(alertId).product(ProductType.CONVEYOR).projectLocation(CONVEYOR_SITE)
                .status("DETECTED").build());
        return conveyorAlertRepository.save(ConveyorAlertEntity.builder()
                .alertId(alertId).assetId("202").plant(CONVEYOR_SITE).defectType("Belt Tear").defectSize("12mm")
                .defectSide("Right").defectReason("Edge damage").defectImageUrl(IMAGE)
                .status("ACTION_RECEIVED").isAlertSync(0).action(action).actionBy("session-" + alertId)
                .actionSenderName(PRESSER_NAME).actionSenderPhone(PRESSER_PHONE)
                .actionTime(LocalDateTime.now().minusMinutes(1)).build());
    }

    // ---------- both ----------

    ActionRequest press(String alertId, String action, String session) {
        ActionRequest r = new ActionRequest();
        r.setAlertId(alertId);
        r.setSessionId(session);
        r.setAction(action);
        r.setActionSender(new ActionSenderDTO(PRESSER_NAME, PRESSER_PHONE));
        return r;
    }

    RaiseAlarmResponse ackSuccess(String alertId) {
        RaiseAlarmRequest r = new RaiseAlarmRequest();
        r.setAlertId(alertId);
        r.setStatus("SUCCESS");
        r.setFeedback("done");
        return alertService.raiseAlarm(r);
    }

    /** Every Notification given to the (mocked) Meta notifier, in order. */
    List<Notification> notifications() {
        ArgumentCaptor<Notification> c = ArgumentCaptor.forClass(Notification.class);
        verify(alertNotifier, atLeast(0)).send(c.capture());
        return c.getAllValues();
    }

    /** Every request given to the (mocked) Zotoc client, in order. */
    List<ZoTokMessageRequest> zotokMessages() {
        ArgumentCaptor<ZoTokMessageRequest> c = ArgumentCaptor.forClass(ZoTokMessageRequest.class);
        verify(zoTokClient, atLeast(0)).sendMessage(c.capture());
        return c.getAllValues();
    }
}
