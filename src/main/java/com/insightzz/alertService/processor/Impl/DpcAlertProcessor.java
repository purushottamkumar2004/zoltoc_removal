package com.insightzz.alertService.processor.Impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.insightzz.alertService.client.ZoTokClient;
import com.insightzz.alertService.dto.*;
import com.insightzz.alertService.entity.AlertMasterEntity;
import com.insightzz.alertService.entity.BotConfigurationEntity;
import com.insightzz.alertService.entity.ConveyorAlertEntity;
import com.insightzz.alertService.entity.DpcAlertEntity;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.processor.AlertProcessor;
import com.insightzz.alertService.repository.AlertMasterRepository;
import com.insightzz.alertService.repository.BotConfigurationRepository;
import com.insightzz.alertService.repository.ConveyorAlertRepository;
import com.insightzz.alertService.repository.DpcAlertRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.insightzz.alertService.enums.ProductType.CONVEYOR;
import static com.insightzz.alertService.enums.ProductType.DPC;

@Component
@RequiredArgsConstructor
@Slf4j
public class DpcAlertProcessor implements AlertProcessor {
    private final ObjectMapper objectMapper;

    private final AlertMasterRepository alertMasterRepository;

    private final DpcAlertRepository dpcAlertRepository;

    private final BotConfigurationRepository botConfigurationRepository;

    private final ZoTokClient zoTokClient;
    @Transactional
    @Override
    public CreateAlertResponse createAlert(CreateAlertRequest request) {
        try {

            DpcAlertRequest conveyor =
                    objectMapper.convertValue(
                            request.getPayload(),
                            DpcAlertRequest.class
                    );

            String alertId = UUID.randomUUID().toString();

            AlertMasterEntity master = AlertMasterEntity.builder()
                    .alertId(alertId)
                    .product(ProductType.DPC)
                    .projectLocation(request.getProjectLocation())
                    .status("DETECTED")
                    .build();

            alertMasterRepository.save(master);

            DpcAlertEntity entity =
                    DpcAlertEntity.builder()
                            .alertId(alertId)
                            .assetId(String.valueOf(conveyor.getAssetId()))
                            .plant(conveyor.getPlant())
                            .defectType(conveyor.getDefectType())
                          //  .defectSize(conveyor.getDefectSize())
                            .defectSide(conveyor.getDefectSide())
                          //  .defectReason(conveyor.getDefectReason())
                            .wheelCount(conveyor.getWheelCount())
                            .defectImageUrl(conveyor.getDefectImageUrl())
                            .status("DETECTED")
                            .isAlertSync(1)
                            .build();

            dpcAlertRepository.save(entity);

            BotConfigurationEntity bot =
                    botConfigurationRepository
                            .findByProductAndProjectLocationAndActiveTrue(
                                    ProductType.DPC,
                                    request.getProjectLocation()
                            )
                            .orElseThrow(() ->
                                    new RuntimeException("Bot Configuration Missing"));

            Map<String, Object> vars = new HashMap<>();

            vars.put("assetId", conveyor.getAssetId());
            vars.put("plant", conveyor.getPlant());
            vars.put("defectType", conveyor.getDefectType());
           // vars.put("defectSize", conveyor.getDefectSize());
            vars.put("defectSide", conveyor.getDefectSide());
           // vars.put("defectAlertReason", conveyor.getDefectReason());
           // log.info("Payload defectAlertReason = {}", conveyor.getDefectReason());
            // vars.put("distance", conveyor.getDistance());
            vars.put("wheelNo", conveyor.getWheelCount());
            vars.put("time", conveyor.getCreateDateTime());
            vars.put("defectImageUrl", conveyor.getDefectImageUrl());
            vars.put("alertId", alertId);
            vars.put("PRODUCT_TYPE", ProductType.DPC.name());

            log.info("Payload Variable= {}", vars);
            BotRequest botRequest =
                    BotRequest.builder()
                            .code(bot.getBotCode())
                            .prefilledVariables(vars)
                            .build();

            ZoTokMessageRequest message =
                    ZoTokMessageRequest.builder()
                            .channelId(bot.getChannelId())
                            .bot(botRequest)
                            .build();

            zoTokClient.sendMessage(message);

            return CreateAlertResponse.builder()
                    .status("SUCCESS")
                    .message("Alert Created")
                    .alertId(alertId)
                    .build();

        } catch (Exception ex) {

            log.error(
                    "Failed to create DPC alert. ProjectLocation={}, Request={}",
                    request.getProjectLocation(),
                    request,
                    ex
            );

            throw new RuntimeException("Failed to create DPC alert", ex);
        }
    }
    // Public method: scheduler will call this method
    public void sendReminderNotification(
            DpcAlertEntity entity,
            BotConfigurationEntity bot) {

        sendDpcNotification(entity, bot);
    }

    // Private method: reuse the existing ZoTok notification logic
    private void sendDpcNotification(
            DpcAlertEntity entity,
            BotConfigurationEntity bot) {

        Map<String, Object> vars = new HashMap<>();

        vars.put("assetId", entity.getAssetId());
        vars.put("plant", entity.getPlant());
        vars.put("defectType", entity.getDefectType());
        vars.put("defectSide", entity.getDefectSide());
        vars.put("wheelNo", entity.getWheelCount());
        vars.put("time", entity.getCreatedAt());
        vars.put("defectImageUrl", entity.getDefectImageUrl());
        vars.put("alertId", entity.getAlertId());
        vars.put("PRODUCT_TYPE", ProductType.DPC.name());

        BotRequest botRequest = BotRequest.builder()
                .code(bot.getBotCode())
                .prefilledVariables(vars)
                .build();

        ZoTokMessageRequest message = ZoTokMessageRequest.builder()
                .channelId(bot.getChannelId())
                .bot(botRequest)
                .build();

        zoTokClient.sendMessage(message);
    }

    @Override
    public AlertStatusResponse status(ActionStatusRequest request) {
        return null;
    }

    @Override
    public AlertDetailsResponse details(ActionDetailsRequest request) {
        return null;
    }

    @Override
    public AlertHistoryResponse history(ActionHistoryRequest request) {
        return null;
    }

    @Override
    public ActionResponse action(ActionRequest request) {

        DpcAlertEntity entity =
                dpcAlertRepository
                        .findByAlertId(request.getAlertId())
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Alert not found : " + request.getAlertId()));

        // Already processed?
        if (!"DETECTED".equalsIgnoreCase(entity.getStatus())) {

            return ActionResponse.builder()
                    .status("IGNORED")
                    .message("Action already processed")
                    .assetId(entity.getAssetId())
                    .alertId(entity.getAlertId())
                    .build();
        }

        entity.setAction(request.getAction());

        entity.setActionBy(request.getSessionId());

        entity.setActionSenderName(
                request.getActionSender().getName());

        entity.setActionSenderPhone(
                request.getActionSender().getEmpId());

        entity.setStatus("ACTION_RECEIVED");

        entity.setIsAlertSync(0);

        entity.setActionTime(LocalDateTime.now());

        dpcAlertRepository.save(entity);

        return ActionResponse.builder()
                .status("SUCCESS")
                .message("Action received successfully")
                .assetId(entity.getAssetId())
                .alertId(entity.getAlertId())
                .build();
    }

    @Override
    public RaiseAlarmResponse raiseAlarm(RaiseAlarmRequest request) {

        if (request.getAlertId() == null || request.getStatus() == null) {

            return RaiseAlarmResponse.builder()
                    .status("FAILURE")
                    // .message("Missing parameters")
                    .productType(ProductType.DPC.name())
                    .build();
        }

        if (!"SUCCESS".equalsIgnoreCase(request.getStatus())) {

            log.warn("Raise Alarm FAILED | alertId={} | status={}",
                    request.getAlertId(),
                    request.getStatus());

            return RaiseAlarmResponse.builder()
                    .status("FAILURE")
                    .productType(ProductType.DPC.name())
                    // .message("Alarm execution failed")
                    .build();
        }

        DpcAlertEntity entity =
                dpcAlertRepository
                        .findByAlertId(request.getAlertId())
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Alert not found : "
                                                + request.getAlertId()));

        if ("ACTION_COMPLETED".equalsIgnoreCase(entity.getStatus())) {

            return RaiseAlarmResponse.builder()
                    .status("SUCCESS")
                    .productType(ProductType.DPC.name())
                    // .message("Alert already completed")
                    .alertId(entity.getAlertId())
                    .feedback(entity.getFeedback())
                    .build();
        }

        entity.setStatus("ACTION_COMPLETED");

        entity.setCompletedTime(LocalDateTime.now());

        entity.setIsAlertSync(1);
        entity.setFeedback(request.getFeedback());
        dpcAlertRepository.save(entity);

        BotConfigurationEntity bot =

                botConfigurationRepository

                        .findByProductAndProjectLocationAndActiveTrue(

                                DPC,

                                entity.getPlant()

                        )

                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Bot Configuration Missing"));

        sendActionCompleted(entity, bot);

        sendAlertClosed(entity, bot);

        return RaiseAlarmResponse.builder()
                .status("SUCCESS")
                .productType(ProductType.DPC.name())
                // .message("Alert finalized successfully")
                .alertId(entity.getAlertId())
                .feedback(entity.getFeedback())
                .build();
    }

    @Override
    public PendingRaiseAlarmResponse pendingRaiseAlarm(String location) {

        Optional<DpcAlertEntity> optional =
                dpcAlertRepository
                        .findFirstByPlantAndIsAlertSyncOrderByActionTimeAsc(
                                location,
                                0
                        );

        if (optional.isEmpty()) {

            return PendingRaiseAlarmResponse.builder()
                    .status("NO_DATA")
                    .build();
        }

        DpcAlertEntity entity = optional.get();

        return PendingRaiseAlarmResponse.builder()

                .status("SUCCESS")

                .productType(ProductType.DPC.name())

                .alertId(entity.getAlertId())

                .assetId(entity.getAssetId())

                .action(entity.getAction())

                .action_sender_name(entity.getActionSenderName())

                .action_time(entity.getActionTime())

                .build();
    }



    private void sendActionCompleted(
            DpcAlertEntity entity,
            BotConfigurationEntity bot) {

        Map<String, Object> vars = new HashMap<>();

        vars.put("action", entity.getAction());
        vars.put("plant", entity.getPlant());
        vars.put("defectType", entity.getDefectType());

        vars.put(
                "time",
                entity.getCompletedTime() == null
                        ? null
                        : entity.getCompletedTime().format(
                        DateTimeFormatter.ofPattern(
                                "dd/MM/yyyy HH:mm"))
        );

        vars.put(
                "wheelNo",
                entity.getWheelCount() == null
                        ? null
                        : String.valueOf(entity.getWheelCount())
        );

        vars.put("alert_id", entity.getAlertId());

        vars.put("PRODUCT_TYPE", ProductType.DPC.name());

        // Dynamic action + fixed "Complete" suffix
        vars.put("status", entity.getAction() + " Complete");

        Map<String, Object> sender = new HashMap<>();

        sender.put("name", entity.getActionSenderName());
        sender.put("empId", entity.getActionSenderPhone());

        vars.put("actionSender", sender);

        BotRequest botRequest = BotRequest.builder()
                .code(bot.getBotCode())
                .prefilledVariables(vars)
                .build();

        ZoTokMessageRequest message = ZoTokMessageRequest.builder()
                .channelId(bot.getChannelId())
                .sessionId(entity.getActionBy())
                .bot(botRequest)
                .build();

        log.info("DPC Action Completed Payload: {}", vars);

        zoTokClient.sendMessage(message);
    }

    private void sendAlertClosed(
            DpcAlertEntity entity,
            BotConfigurationEntity bot) {

        Map<String, Object> vars = new HashMap<>();

        vars.put("PRODUCT_TYPE", ProductType.DPC.name());

        vars.put("action", entity.getAction());

        vars.put("plant", entity.getPlant());

        vars.put("assetId", entity.getAssetId());

        vars.put("defectType", entity.getDefectType());

        vars.put(
                "time",
                entity.getCompletedTime() == null
                        ? null
                        : entity.getCompletedTime().format(
                        DateTimeFormatter.ofPattern(
                                "dd/MM/yyyy HH:mm:ss"))
        );

        vars.put("alert_id", entity.getAlertId());

        vars.put("status", "Alert Closed");

        Map<String, Object> sender = new HashMap<>();

        sender.put(
                "name",
                entity.getActionSenderName());

        sender.put(
                "empId",
                entity.getActionSenderPhone());

        vars.put(
                "actionSender",
                sender);

        BotRequest botRequest =
                BotRequest.builder()
                        .code(bot.getBotCode())
                        .prefilledVariables(vars)
                        .build();

        ZoTokMessageRequest message =
                ZoTokMessageRequest.builder()
                        .channelId(bot.getChannelId())
                        .sessionId(entity.getActionBy())
                        .bot(botRequest)
                        .build();

        zoTokClient.sendMessage(message);
    }
}
