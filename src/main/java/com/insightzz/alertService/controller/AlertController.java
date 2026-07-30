package com.insightzz.alertService.controller;

import com.insightzz.alertService.dto.*;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.service.AlertService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/alerts")
@RequiredArgsConstructor
public class AlertController {

    private final AlertService alertService;

    @PostMapping("/internal/create")
    public ResponseEntity<CreateAlertResponse> createAlert(
            @RequestBody CreateAlertRequest request) {

        return ResponseEntity.ok(
                alertService.createAlert(request)
        );
    }

    @PostMapping("/action")
    public ResponseEntity<ActionResponse> action(
            @RequestBody ActionRequest request) {
        log.info("Action Request : {}", request);
        return ResponseEntity.ok(
                alertService.action(request)
        );
    }

    @PostMapping("/{location}/raiseAlarm")
    public ResponseEntity<RaiseAlarmResponse> raiseAlarm(
            @RequestBody RaiseAlarmRequest request) {

        return ResponseEntity.ok(
                alertService.raiseAlarm(request)
        );
    }

    @GetMapping("/{product}/{location}/pendingRaiseAlarm")
    public ResponseEntity<PendingRaiseAlarmResponse> pendingAlert(

            @PathVariable ProductType product, @PathVariable String location) {

        return ResponseEntity.ok(

                alertService.pendingRaiseAlarm(product,location)

        );

    }

    @GetMapping("/status")
    public ResponseEntity<AlertStatusResponse> status(
            @RequestParam String alertId,
            @RequestParam String assetId) {

        ActionStatusRequest request = new ActionStatusRequest();
        request.setAlertId(alertId);
        request.setAssetId(assetId);

        log.info("{}", request);
        log.info("AlertId={}", request.getAlertId());

        return ResponseEntity.ok(alertService.status(request));
    }

    @GetMapping("/details")
    public ResponseEntity<AlertDetailsResponse> details(
            @RequestParam String alertId,
            @RequestParam String assetId) {

        ActionDetailsRequest request = new ActionDetailsRequest();
        request.setAlertId(alertId);
        request.setAssetId(assetId);

        return ResponseEntity.ok(
                alertService.details(request)
        );
    }

    @GetMapping("/history")
    public ResponseEntity<AlertHistoryResponse> history(
            @RequestParam String alertId,
            @RequestParam String assetId) {

        ActionHistoryRequest request = new ActionHistoryRequest();
        request.setAlertId(alertId);
        request.setAssetId(assetId);

        return ResponseEntity.ok(
                alertService.history(request)
        );
    }
}
