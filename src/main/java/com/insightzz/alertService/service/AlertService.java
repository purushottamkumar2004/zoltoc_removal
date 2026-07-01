package com.insightzz.alertService.service;

import com.insightzz.alertService.dto.*;
import com.insightzz.alertService.enums.ProductType;

public interface AlertService {
    CreateAlertResponse createAlert(CreateAlertRequest request);

    ActionResponse action(ActionRequest request);

    RaiseAlarmResponse raiseAlarm(RaiseAlarmRequest request);

    AlertStatusResponse status(ActionStatusRequest request);

    AlertDetailsResponse details(ActionDetailsRequest request);

    AlertHistoryResponse history(ActionHistoryRequest request);

    PendingRaiseAlarmResponse pendingRaiseAlarm(ProductType product, String location);
}
