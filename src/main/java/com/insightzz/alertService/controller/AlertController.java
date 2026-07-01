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
            @RequestBody ActionStatusRequest request) {

        return ResponseEntity.ok(
                alertService.status(request)
        );
    }

    @GetMapping("/details")
    public ResponseEntity<AlertDetailsResponse> details(
            @RequestBody ActionDetailsRequest request) {

        return ResponseEntity.ok(
                alertService.details(request)
        );
    }

    @GetMapping("/history")
    public ResponseEntity<AlertHistoryResponse> history(
            @RequestBody ActionHistoryRequest request) {

        return ResponseEntity.ok(
                alertService.history(request)
        );
    }
}
