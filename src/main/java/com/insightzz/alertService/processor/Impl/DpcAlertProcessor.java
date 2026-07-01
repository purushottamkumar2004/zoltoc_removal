package com.insightzz.alertService.processor.Impl;

import com.insightzz.alertService.dto.*;
import com.insightzz.alertService.processor.AlertProcessor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DpcAlertProcessor implements AlertProcessor {

    @Override
    public CreateAlertResponse createAlert(CreateAlertRequest request) {
        return null;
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
        return null;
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
