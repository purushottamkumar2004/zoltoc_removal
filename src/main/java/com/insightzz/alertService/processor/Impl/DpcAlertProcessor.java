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
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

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
        return null;
    }

    @Override
    public PendingRaiseAlarmResponse pendingRaiseAlarm(String location) {
        return null;
    }
}
