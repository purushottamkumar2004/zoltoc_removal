package com.insightzz.alertService.service.Impl;

import com.insightzz.alertService.dto.*;
import com.insightzz.alertService.entity.AlertMasterEntity;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.factory.AlertProcessorFactory;
import com.insightzz.alertService.repository.AlertMasterRepository;
import com.insightzz.alertService.service.AlertService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AlertServiceImpl implements AlertService {
    private final AlertProcessorFactory processorFactory;

    private final AlertMasterRepository alertMasterRepository;


    private AlertMasterEntity getAlertMaster(String alertId) {

        return alertMasterRepository
                .findByAlertId(alertId)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Alert not found : " + alertId));

    }

    @Override
    public CreateAlertResponse createAlert(CreateAlertRequest request) {

        return processorFactory
                .getProcessor(request.getProduct())
                .createAlert(request);

    }

    @Override
    public ActionResponse action(ActionRequest request) {

        AlertMasterEntity master =
                getAlertMaster(request.getAlertId());

        return processorFactory
                .getProcessor(master.getProduct())
                .action(request);

    }

    @Override
    public AlertStatusResponse status(ActionStatusRequest request) {

        AlertMasterEntity master =
                getAlertMaster(request.getAlertId());

        return processorFactory
                .getProcessor(master.getProduct())
                .status(request);

    }

    @Override
    public AlertDetailsResponse details(ActionDetailsRequest request) {

        AlertMasterEntity master =
                getAlertMaster(request.getAlertId());

        return processorFactory
                .getProcessor(master.getProduct())
                .details(request);

    }

    @Override
    public AlertHistoryResponse history(ActionHistoryRequest request) {

        AlertMasterEntity master =
                getAlertMaster(request.getAlertId());

        return processorFactory
                .getProcessor(master.getProduct())
                .history(request);

    }

    @Override
    public PendingRaiseAlarmResponse pendingRaiseAlarm(ProductType product, String location) {
        return processorFactory
                .getProcessor(product)
                .pendingRaiseAlarm(location);
    }



    @Override
    public RaiseAlarmResponse raiseAlarm(RaiseAlarmRequest request) {

        // F6: a missing or unknown alertId answers FAILURE instead of throwing (nothing to change).
        if (request.getAlertId() == null) {
            return RaiseAlarmResponse.builder().status("FAILURE").build();
        }

        Optional<AlertMasterEntity> master =
                alertMasterRepository.findByAlertId(request.getAlertId());

        if (master.isEmpty()) {
            log.warn("Raise Alarm for unknown alertId={} | status={}",
                    request.getAlertId(), request.getStatus());
            return RaiseAlarmResponse.builder().status("FAILURE").build();
        }

        return processorFactory
                .getProcessor(master.get().getProduct())
                .raiseAlarm(request);

    }
}
