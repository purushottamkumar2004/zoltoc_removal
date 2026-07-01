package com.insightzz.alertService.processor;

import com.insightzz.alertService.dto.*;

public interface AlertProcessor {
    CreateAlertResponse createAlert(CreateAlertRequest request);

    ActionResponse action(ActionRequest request);

    AlertStatusResponse status(ActionStatusRequest request);

    AlertDetailsResponse details(ActionDetailsRequest request);

    AlertHistoryResponse history(ActionHistoryRequest request);

    RaiseAlarmResponse raiseAlarm(RaiseAlarmRequest request);

    PendingRaiseAlarmResponse pendingRaiseAlarm(String location);
}
