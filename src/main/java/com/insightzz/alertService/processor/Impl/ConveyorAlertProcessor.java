package com.insightzz.alertService.processor.Impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.insightzz.alertService.dto.*;
import com.insightzz.alertService.entity.AlertMasterEntity;
import com.insightzz.alertService.entity.BotConfigurationEntity;
import com.insightzz.alertService.entity.ConveyorAlertEntity;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.processor.AlertProcessor;
import com.insightzz.alertService.repository.AlertMasterRepository;
import com.insightzz.alertService.repository.BotConfigurationRepository;
import com.insightzz.alertService.repository.ConveyorAlertRepository;
import com.insightzz.alertService.service.notify.AlertSender;
import com.insightzz.alertService.whatsapp.api.NotificationKind;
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

@Slf4j
@Component
@RequiredArgsConstructor
public class ConveyorAlertProcessor implements AlertProcessor {
    private final ObjectMapper objectMapper;

    private final AlertMasterRepository alertMasterRepository;

    private final ConveyorAlertRepository conveyorAlertRepository;

    private final BotConfigurationRepository botConfigurationRepository;

    // Every WhatsApp message goes through AlertSender (ZOTOC or META per product + location, F5).
    private final AlertSender alertSender;
    @Transactional
    @Override
    public CreateAlertResponse createAlert(CreateAlertRequest request) {

        try {

            ConveyorAlertRequest conveyor =
                    objectMapper.convertValue(
                            request.getPayload(),
                            ConveyorAlertRequest.class
                    );

            String alertId = UUID.randomUUID().toString();

            AlertMasterEntity master = AlertMasterEntity.builder()
                    .alertId(alertId)
                    .product(CONVEYOR)
                    .projectLocation(request.getProjectLocation())
                    .status("DETECTED")
                    .build();

            alertMasterRepository.save(master);

            ConveyorAlertEntity entity =
                    ConveyorAlertEntity.builder()
                            .alertId(alertId)
                            .assetId(String.valueOf(conveyor.getAssetId()))
                            .plant(conveyor.getPlant())
                            .defectType(conveyor.getDefectType())
                            .defectSize(conveyor.getDefectSize())
                            .defectSide(conveyor.getDefectSide())
                            .defectReason(conveyor.getDefectReason())
                            .defectImageUrl(conveyor.getDefectImageUrl())
                            .status("DETECTED")
                            .isAlertSync(1)
                            .build();

            conveyorAlertRepository.save(entity);

            // ZOTOC only; a META site needs no bot_configuration row (F18).
            BotConfigurationEntity bot = alertSender.usesMeta(CONVEYOR, request.getProjectLocation())
                    ? null
                    : botConfigurationRepository
                            .findByProductAndProjectLocationAndActiveTrue(
                                    CONVEYOR,
                                    request.getProjectLocation()
                            )
                            .orElseThrow(() ->
                                    new RuntimeException("Bot Configuration Missing"));

            Map<String, Object> vars = new HashMap<>();

            vars.put("assetId", conveyor.getAssetId());
            vars.put("plant", conveyor.getPlant());
            vars.put("defectType", conveyor.getDefectType());
            vars.put("defectSize", conveyor.getDefectSize());
            vars.put("defectSide", conveyor.getDefectSide());
            vars.put("defectAlertReason", conveyor.getDefectReason());
            log.info("Payload defectAlertReason = {}", conveyor.getDefectReason());
           // vars.put("distance", conveyor.getDistance());
            vars.put("time", conveyor.getCreateDateTime());
            vars.put("defectImageUrl", conveyor.getDefectImageUrl());
            vars.put("alertId", alertId);
            vars.put("PRODUCT_TYPE", ProductType.CONVEYOR.name());

            log.info("Payload Variable= {}", vars);

            alertSender.send(
                    NotificationKind.NEW_ALERT,
                    CONVEYOR,
                    request.getProjectLocation(),
                    alertId,
                    bot,
                    null,
                    null,
                    vars);

            return CreateAlertResponse.builder()
                    .status("SUCCESS")
                    .message("Alert Created")
                    .alertId(alertId)
                    .build();

        } catch (Exception ex) {

            log.error(
                    "Failed to create conveyor alert. ProjectLocation={}, Request={}",
                    request.getProjectLocation(),
                    request,
                    ex
            );

            throw new RuntimeException("Failed to create conveyor alert", ex);
        }
    }

    @Override
    public AlertStatusResponse status(ActionStatusRequest request) {

        ConveyorAlertEntity entity =
                conveyorAlertRepository
                        .findByAlertId(request.getAlertId())
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Alert not found : " + request.getAlertId()));

        ActionSenderDTO sender =
                ActionSenderDTO.builder()
                        .name(entity.getActionSenderName())
                        .empId(entity.getActionSenderPhone())
                        .build();

        return AlertStatusResponse.builder()
                .alertId(entity.getAlertId())
                .productType(ProductType.CONVEYOR.name())
                .assetId(entity.getAssetId())
                .plant(entity.getPlant())
                .status(entity.getStatus())
                .action(entity.getAction())
                .actionTime(
                        entity.getActionTime() == null
                                ? null
                                : entity.getActionTime().toString()
                )
                .actionSender(sender)
                .build();
    }

    @Override
    public AlertDetailsResponse details(ActionDetailsRequest request) {

        ConveyorAlertEntity entity =
                conveyorAlertRepository
                        .findByAlertId(request.getAlertId())
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Alert not found : "
                                                + request.getAlertId()));

        ActionSenderDTO sender =
                ActionSenderDTO.builder()
                        .name(entity.getActionSenderName())
                        .empId(entity.getActionSenderPhone())
                        .build();

        return AlertDetailsResponse.builder()

                .alertId(entity.getAlertId())

                .productType(ProductType.CONVEYOR.name())

                .assetId(entity.getAssetId())

                .plant(entity.getPlant())

                .defectType(entity.getDefectType())

                .defectSize(entity.getDefectSize())

                .defectSide(entity.getDefectSide())

               // .distance(entity.getDistance())

                .status(entity.getStatus())

                .action(entity.getAction())

                .actionTime(
                        entity.getActionTime() == null
                                ? null
                                : entity.getActionTime().toString()
                )

                .actionSender(sender)

                .build();
    }

    @Override
    public AlertHistoryResponse history(ActionHistoryRequest request) {

        ConveyorAlertEntity entity =
                conveyorAlertRepository
                        .findByAlertId(request.getAlertId())
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Alert not found : "
                                                + request.getAlertId()));

        ActionSenderDTO sender =
                ActionSenderDTO.builder()
                        .name(entity.getActionSenderName())
                        .empId(entity.getActionSenderPhone())
                        .build();

        return AlertHistoryResponse.builder()

                        .alertId(entity.getAlertId())

                        .productType(ProductType.CONVEYOR.name())

                        .assetId(entity.getAssetId())

                        .plant(entity.getPlant())

                        .action(entity.getAction())

                        .status(entity.getStatus())

                        .actionTime(
                                entity.getActionTime() == null
                                        ? null
                                        : entity.getActionTime().toString())

                        .completedTime(
                                entity.getCompletedTime() == null
                                        ? null
                                        : entity.getCompletedTime().toString())

                        .actionSender(sender)

                        .build();


    }

    @Override
    @Transactional
    public ActionResponse action(ActionRequest request) {

        ConveyorAlertEntity entity =
                conveyorAlertRepository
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
                    .productType(ProductType.CONVEYOR.name())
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

        conveyorAlertRepository.save(entity);

        return ActionResponse.builder()
                .status("SUCCESS")
                .message("Action received successfully")
                .assetId(entity.getAssetId())
                .productType(ProductType.CONVEYOR.name())
                .alertId(entity.getAlertId())
                .build();
    }

    @Override
    public PendingRaiseAlarmResponse pendingRaiseAlarm(String location) {

        Optional<ConveyorAlertEntity> optional =
                conveyorAlertRepository
                        .findFirstByPlantAndIsAlertSyncOrderByActionTimeAsc(
                                location,
                                0
                        );

        if (optional.isEmpty()) {

            return PendingRaiseAlarmResponse.builder()
                    .status("NO_DATA")
                    .build();
        }

        ConveyorAlertEntity entity = optional.get();

        return PendingRaiseAlarmResponse.builder()

                .status("SUCCESS")

                .productType(ProductType.CONVEYOR.name())

                .alertId(entity.getAlertId())

                .assetId(entity.getAssetId())

                .action(entity.getAction())

                .action_sender_name(entity.getActionSenderName())

                .action_time(entity.getActionTime())

                .build();

    }

    @Override
    @Transactional
    public RaiseAlarmResponse raiseAlarm(RaiseAlarmRequest request) {

        if (request.getAlertId() == null
                || request.getStatus() == null
                || request.getStatus().isBlank()) {

            return RaiseAlarmResponse.builder()
                    .status("FAILURE")
                   // .message("Missing parameters")
                    .productType(ProductType.CONVEYOR.name())
                    .build();
        }

        if (!"SUCCESS".equalsIgnoreCase(request.getStatus())) {

            log.warn("Raise Alarm FAILED | alertId={} | status={} | feedback={}",
                    request.getAlertId(),
                    request.getStatus(),
                    request.getFeedback());

            // D-008 / F6: a failed ACK closes the pending action so it no longer blocks the plant.
            // Only ACTION_RECEIVED rows change. conveyor_alert has no feedback column (no new column in F6),
            // so the plant's feedback is only logged above.
            conveyorAlertRepository.findByAlertId(request.getAlertId())
                    .filter(e -> "ACTION_RECEIVED".equalsIgnoreCase(e.getStatus()))
                    .ifPresent(e -> {
                        e.setStatus("ACTION_FAILED");
                        e.setIsAlertSync(1);
                        e.setCompletedTime(LocalDateTime.now());
                        conveyorAlertRepository.save(e);
                    });

            // No follow-up message for a failed ACK; plant-facing answer unchanged (CONTRACTS 11).
            return RaiseAlarmResponse.builder()
                    .status("FAILURE")
                    .productType(ProductType.CONVEYOR.name())
                   // .message("Alarm execution failed")
                    .build();
        }

        ConveyorAlertEntity entity =
                conveyorAlertRepository
                        .findByAlertId(request.getAlertId())
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Alert not found : "
                                                + request.getAlertId()));

        if ("ACTION_COMPLETED".equalsIgnoreCase(entity.getStatus())) {

            return RaiseAlarmResponse.builder()
                    .status("SUCCESS")
                    .productType(ProductType.CONVEYOR.name())
                   // .message("Alert already completed")
                    .alertId(entity.getAlertId())
                    .build();
        }

        entity.setStatus("ACTION_COMPLETED");

        entity.setCompletedTime(LocalDateTime.now());

        entity.setIsAlertSync(1);

        conveyorAlertRepository.save(entity);

        // ZOTOC only; a META site needs no bot_configuration row (F18).
        BotConfigurationEntity bot = alertSender.usesMeta(CONVEYOR, entity.getPlant())

                ? null

                : botConfigurationRepository

                        .findByProductAndProjectLocationAndActiveTrue(

                                CONVEYOR,

                                entity.getPlant()

                        )

                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Bot Configuration Missing"));

        sendActionCompleted(entity, bot);

        sendAlertClosed(entity, bot);

        return RaiseAlarmResponse.builder()
                .status("SUCCESS")
                .productType(ProductType.CONVEYOR.name())
               // .message("Alert finalized successfully")
                .alertId(entity.getAlertId())
                .build();
    }

    private void sendActionCompleted(
            ConveyorAlertEntity entity,
            BotConfigurationEntity bot) {

        Map<String, Object> vars = new HashMap<>();

        vars.put("PRODUCT_TYPE", ProductType.CONVEYOR.name());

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
                                "dd/MM/yyyy HH:mm"))
        );

        vars.put("alert_id", entity.getAlertId());

        vars.put("status", "Action Completed");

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

        alertSender.send(
                NotificationKind.ACTION_COMPLETED,
                CONVEYOR,
                entity.getPlant(),
                entity.getAlertId(),
                bot,
                entity.getActionBy(),
                entity.getActionSenderPhone(),
                vars);

    }
    private void sendAlertClosed(
            ConveyorAlertEntity entity,
            BotConfigurationEntity bot) {

        Map<String, Object> vars = new HashMap<>();

        vars.put("PRODUCT_TYPE", ProductType.CONVEYOR.name());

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

        alertSender.send(
                NotificationKind.ALERT_CLOSED,
                CONVEYOR,
                entity.getPlant(),
                entity.getAlertId(),
                bot,
                entity.getActionBy(),
                entity.getActionSenderPhone(),
                vars);
    }
}
