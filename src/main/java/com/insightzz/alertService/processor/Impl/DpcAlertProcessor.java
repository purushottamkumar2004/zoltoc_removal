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
import java.util.*;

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
//    @Transactional
//    @Override
//    public CreateAlertResponse createAlert(CreateAlertRequest request) {
//        try {
//
//            DpcAlertRequest conveyor =
//                    objectMapper.convertValue(
//                            request.getPayload(),
//                            DpcAlertRequest.class
//                    );
//
//            String alertId = UUID.randomUUID().toString();
//
//            AlertMasterEntity master = AlertMasterEntity.builder()
//                    .alertId(alertId)
//                    .product(ProductType.DPC)
//                    .projectLocation(request.getProjectLocation())
//                    .status("DETECTED")
//                    .build();
//
//            alertMasterRepository.save(master);
//
//            DpcAlertEntity entity =
//                    DpcAlertEntity.builder()
//                            .alertId(alertId)
//                            .assetId(String.valueOf(conveyor.getAssetId()))
//                            .plant(conveyor.getPlant())
//                            .defectType(conveyor.getDefectType())
//                          //  .defectSize(conveyor.getDefectSize())
//                            .defectSide(conveyor.getDefectSide())
//                          //  .defectReason(conveyor.getDefectReason())
//                            .wheelCount(conveyor.getWheelCount())
//                            .defectImageUrl(conveyor.getDefectImageUrl())
//                            .status("DETECTED")
//                            .isAlertSync(1)
//                            .build();
//
//            dpcAlertRepository.save(entity);
//
//            BotConfigurationEntity bot =
//                    botConfigurationRepository
//                            .findByProductAndProjectLocationAndActiveTrue(
//                                    ProductType.DPC,
//                                    request.getProjectLocation()
//                            )
//                            .orElseThrow(() ->
//                                    new RuntimeException("Bot Configuration Missing"));
//
//            Map<String, Object> vars = new HashMap<>();
//
//            vars.put("assetId", conveyor.getAssetId());
//            vars.put("plant", conveyor.getPlant());
//            vars.put("defectType", conveyor.getDefectType());
//           // vars.put("defectSize", conveyor.getDefectSize());
//            vars.put("defectSide", conveyor.getDefectSide());
//           // vars.put("defectAlertReason", conveyor.getDefectReason());
//           // log.info("Payload defectAlertReason = {}", conveyor.getDefectReason());
//            // vars.put("distance", conveyor.getDistance());
//            vars.put("wheelNo", conveyor.getWheelCount());
//            vars.put(
//                    "time",
//                    conveyor.getCreateDateTime() == null
//                            ? null
//                            : LocalDateTime.parse(
//                            conveyor.getCreateDateTime(),
//                            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
//                    ).format(DateTimeFormatter.ofPattern("HH:mm"))
//            );
//            vars.put("defectImageUrl", conveyor.getDefectImageUrl());
//            vars.put("alertId", alertId);
//            vars.put("PRODUCT_TYPE", ProductType.DPC.name());
//
//            log.info("Payload Variable= {}", vars);
//            BotRequest botRequest =
//                    BotRequest.builder()
//                            .code(bot.getBotCode())
//                            .prefilledVariables(vars)
//                            .build();
//
//            ZoTokMessageRequest message =
//                    ZoTokMessageRequest.builder()
//                            .channelId(bot.getChannelId())
//                            .bot(botRequest)
//                            .build();
//
//            zoTokClient.sendMessage(message);
//
//            return CreateAlertResponse.builder()
//                    .status("SUCCESS")
//                    .message("Alert Created")
//                    .alertId(alertId)
//                    .build();
//
//        } catch (Exception ex) {
//
//            log.error(
//                    "Failed to create DPC alert. ProjectLocation={}, Request={}",
//                    request.getProjectLocation(),
//                    request,
//                    ex
//            );
//
//            throw new RuntimeException("Failed to create DPC alert", ex);
//        }
//    }

    @Transactional
    @Override
    public CreateAlertResponse createAlert(CreateAlertRequest request) {

        try {
            DpcAlertRequest conveyor =
                    objectMapper.convertValue(
                            request.getPayload(),
                            DpcAlertRequest.class
                    );

            // Generate a new alert ID for the current detection.
            String alertId = UUID.randomUUID().toString();

            // Save master alert.
            AlertMasterEntity master = AlertMasterEntity.builder()
                    .alertId(alertId)
                    .product(ProductType.DPC)
                    .projectLocation(request.getProjectLocation())
                    .status("DETECTED")
                    .build();

            alertMasterRepository.save(master);

            // Save current DPC defect.
            DpcAlertEntity entity = DpcAlertEntity.builder()
                    .alertId(alertId)
                    .assetId(String.valueOf(conveyor.getAssetId()))
                    .plant(conveyor.getPlant())
                    .defectType(conveyor.getDefectType())
                    .defectSide(conveyor.getDefectSide())
                    .wheelCount(conveyor.getWheelCount())
                    .defectImageUrl(conveyor.getDefectImageUrl())
                    .status("DETECTED")
                    .isAlertSync(1)
                    .build();

            dpcAlertRepository.save(entity);

            /*
             * Find a previously skipped defect that matches:
             * 1. defectType
             * 2. defectSide
             * 3. wheelCount
             *
             * It must have been skipped at least 3 days ago.
             */
          //  LocalDateTime cutoffTime = LocalDateTime.now().minusDays(3);
            // Testing: 3 days and 30 minutes
            LocalDateTime cutoffTime =
                    LocalDateTime.now()
                            //.minusDays(3)
                            .minusMinutes(5);

            List<DpcAlertEntity> previousSkipped =
                    dpcAlertRepository.findPreviousSkippedDefects(
                            conveyor.getDefectType(),
                            conveyor.getDefectSide(),
                            String.valueOf(conveyor.getWheelCount()),
                            cutoffTime
                    );

            DpcAlertEntity previousSkip =
                    previousSkipped.isEmpty()
                            ? null
                            : previousSkipped.get(0);

            // False = new defect; true = re-alert after a previous skip.
            boolean skipDefect = previousSkip != null;

            // Find active DPC bot configuration.
            BotConfigurationEntity bot =
                    botConfigurationRepository
                            .findByProductAndProjectLocationAndActiveTrue(
                                    ProductType.DPC,
                                    request.getProjectLocation()
                            )
                            .orElseThrow(() ->
                                    new RuntimeException(
                                            "Bot Configuration Missing"));

            // Prepare ZoTok variables.
            Map<String, Object> vars = new HashMap<>();

            vars.put("assetId", conveyor.getAssetId());
            vars.put("plant", conveyor.getPlant());
            vars.put("defectType", conveyor.getDefectType());
            vars.put("defectSide", conveyor.getDefectSide());
            vars.put("wheelNo", conveyor.getWheelCount());

            vars.put(
                    "time",
                    formatCreateTime(conveyor.getCreateDateTime())
            );

            vars.put("defectImageUrl", conveyor.getDefectImageUrl());
            vars.put("alertId", alertId);
            vars.put("PRODUCT_TYPE", ProductType.DPC.name());

            // Template selection flag.
            vars.put("skipDefect", skipDefect);

            if (skipDefect) {

                // Information about the previous skipped occurrence.
                vars.put("previousAlertId", previousSkip.getAlertId());
                vars.put("previousAction", previousSkip.getAction());
                vars.put("skippedBy", previousSkip.getActionSenderName());

                vars.put(
                        "skippedDate",
                        previousSkip.getActionTime() == null
                                ? null
                                : previousSkip.getActionTime().format(
                                DateTimeFormatter.ofPattern(
                                        "dd MMM h:mm a",
                                        Locale.ENGLISH
                                )
                        )
                );

                vars.put("reAlertTitle", "Still detected after skip");

            } else {
                // Do not populate previous-skip details for a new defect.
                vars.put("previousAlertId", null);
                vars.put("previousAction", null);
                vars.put("skippedBy", null);
                vars.put("skippedDate", null);
                vars.put("reAlertTitle", null);
            }

            log.info(
                    "DPC alert payload | alertId={} | skipDefect={} | previousAlertId={}",
                    alertId,
                    skipDefect,
                    previousSkip == null ? null : previousSkip.getAlertId()
            );

            BotRequest botRequest = BotRequest.builder()
                    .code(bot.getBotCode())
                    .prefilledVariables(vars)
                    .build();

            ZoTokMessageRequest message = ZoTokMessageRequest.builder()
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

    private String formatCreateTime(String createDateTime) {

        if (createDateTime == null || createDateTime.isBlank()) {
            return null;
        }

        return LocalDateTime.parse(
                createDateTime,
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        ).format(
                DateTimeFormatter.ofPattern("dd MMM h:mm a", Locale.ENGLISH)
        );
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
        // Convert LocalDateTime to HH:mm String
        String formattedTime = entity.getCreatedAt() != null
                ? entity.getCreatedAt().format(
                DateTimeFormatter.ofPattern(
                        "dd MMM h:mm a", Locale.ENGLISH))
                : "";

        vars.put("time", formattedTime);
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

            ActionResponse response = ActionResponse.builder()
                    .status("IGNORED")
                    .message("Action already processed")
                    .productType(ProductType.DPC.name())
                    .assetId(entity.getAssetId())
                    .alertId(entity.getAlertId())
                    .actionSenderName(entity.getActionSenderName())
                    .actionTime(
                            entity.getActionTime() == null
                                    ? null
                                    : entity.getActionTime().format(
                                    DateTimeFormatter.ofPattern(
                                            "dd MMM h:mm a",
                                            Locale.ENGLISH))
                    )
                    .build();

            log.info("DPC ActionResponse: {}", response);
            return response;
        }

        entity.setAction(request.getAction());

        entity.setActionBy(request.getSessionId());

        entity.setActionSenderName(
                request.getActionSender().getName());

        entity.setActionSenderPhone(
                request.getActionSender().getEmpId());

        entity.setStatus("ACTION_RECEIVED");

        entity.setIsAlertSync(0);

        //entity.setActionTime(LocalDateTime.now());

        LocalDateTime actionTime = LocalDateTime.now();
        entity.setActionTime(actionTime);

        dpcAlertRepository.save(entity);

        ActionResponse.ActionResponseBuilder responseBuilder =
                ActionResponse.builder()
                        .status("SUCCESS")
                        .message("Action received successfully")
                        .productType(ProductType.DPC.name())
                        .assetId(entity.getAssetId())
                        .alertId(entity.getAlertId())
                        .actionSenderName(entity.getActionSenderName())
                        .actionTime(
                                entity.getActionTime() == null
                                        ? null
                                        : entity.getActionTime().format(
                                        DateTimeFormatter.ofPattern(
                                                "dd MMM h:mm a",
                                                Locale.ENGLISH
                                        )
                                )
                        );

// Only for Skip Defect
        if ("Skip Defect".equalsIgnoreCase(request.getAction())) {

//            String returnMessage =
//                    "Returns " + actionTime.plusDays(3).format(
//                            DateTimeFormatter.ofPattern(
//                                    "dd MMM h:mm a",
//                                    Locale.ENGLISH
//                            )
//                    ) + " if still seen";
//
//            responseBuilder.message(returnMessage);
            BotConfigurationEntity bot =

                    botConfigurationRepository

                            .findByProductAndProjectLocationAndActiveTrue(

                                    DPC,

                                    entity.getPlant()

                            )

                            .orElseThrow(() ->
                                    new RuntimeException(
                                            "Bot Configuration Missing"));

            // Fetch active DPC bot using your existing bot lookup logic
        //    BotConfigurationEntity bot = /* existing DPC bot lookup */;

            sendSkipDefectNotification(entity, bot);

        } else if ("False Defect".equalsIgnoreCase(request.getAction())) {

            responseBuilder.message(
                    "Sent to the Insightzz Vision Team for Review"
            );
        }

        ActionResponse response = responseBuilder.build();
        log.info("DPC ActionResponse: {}", response);
        return response;

    }

    private void sendSkipDefectNotification(
            DpcAlertEntity entity,
            BotConfigurationEntity bot) {

        Map<String, Object> vars = new HashMap<>();

        // Action date and time
        vars.put(
                "time",
                entity.getActionTime() == null
                        ? null
                        : entity.getActionTime().format(
                        DateTimeFormatter.ofPattern(
                                "dd MMM h:mm a",
                                Locale.ENGLISH
                        )
                )
        );

        // Return time: 3 days after Skip Defect action
        vars.put(
                "returnTime",
                entity.getActionTime() == null
                        ? null
                        : entity.getActionTime().plusDays(3).format(
                        DateTimeFormatter.ofPattern(
                                "dd MMM h:mm a",
                                Locale.ENGLISH
                        )
                )
        );

        // Employee who skipped the defect
       // vars.put("actionSenderName", entity.getActionSenderName());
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

        log.info("DPC Skip Defect Payload: {}", vars);

        zoTokClient.sendMessage(message);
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
                                "dd MMM h:mm a",
                                Locale.ENGLISH
                        )
                )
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
// Return time only for Skip Defect
        if ("Skip Defect".equalsIgnoreCase(entity.getAction())) {

            vars.put(
                    "returnTime",
                    entity.getActionTime() == null
                            ? null
                            : entity.getActionTime().plusDays(3).format(
                            DateTimeFormatter.ofPattern(
                                    "dd MMM h:mm a",
                                    Locale.ENGLISH
                            )
                    )
            );
        }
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
