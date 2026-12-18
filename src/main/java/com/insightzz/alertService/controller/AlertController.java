package com.insightzz.alertService.controller;

import com.insightzz.alertService.config.openapi.ApiExamples;
import com.insightzz.alertService.config.openapi.ApiTags;
import com.insightzz.alertService.dto.*;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.service.AlertService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * The alertService REST API (CONTRACTS 3). The OpenAPI annotations (F22) only document the endpoints;
 * paths, bodies and answers are unchanged.
 */
@Slf4j
@RestController
@RequestMapping("/api/alerts")
@RequiredArgsConstructor
public class AlertController {

    private static final String JSON = "application/json";
    private static final String DESC_500_UNKNOWN_ALERT =
            "Unknown alertId (no exception handler: Spring's default error body).";

    private final AlertService alertService;

    @Operation(
            tags = ApiTags.CREATE,
            summary = "Create an alert and send it on WhatsApp",
            description = """
                    **Who calls it:** the main server backend, after the plant's data sync has posted a new defect to it.

                    **What it does:** saves the alert (`alert_master` + `dpc_alert` or `conveyor_alert`, status DETECTED, \
                    new UUID `alertId`) and sends the WhatsApp alert with the three buttons to the site's people, through \
                    the provider set for the site (`alerts.provider.<product>.<location>`: ZOTOC or META).

                    DPC only: if the same plant, defect type, side and wheel was skipped at least \
                    `alerts.dpc.skip-realert-after` ago (default 3 days), the "Still detected after skip" alert is sent instead.

                    `payload` depends on `product`: DPC uses `wheelCount`; CONVEYOR uses `defectSize` and `defectReason`. \
                    `createDateTime` is `yyyy-MM-dd HH:mm:ss` (IST). A failed WhatsApp send is logged and does not fail this call.""",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = CreateAlertRequest.class),
                            examples = {
                                    @ExampleObject(name = "DPC UTCL-Baga", summary = "DPC defect from UTCL-Baga (local run example)",
                                            value = ApiExamples.CREATE_DPC_REQUEST),
                                    @ExampleObject(name = "Conveyor", summary = "Conveyor defect (illustrative site name)",
                                            value = ApiExamples.CREATE_CONVEYOR_REQUEST)
                            })),
            responses = {
                    @ApiResponse(responseCode = "200", description = "SUCCESS: alert saved; `alertId` identifies it from now on.",
                            content = @Content(mediaType = JSON,
                                    schema = @Schema(implementation = CreateAlertResponse.class),
                                    examples = @ExampleObject(name = "SUCCESS", value = ApiExamples.CREATE_SUCCESS))),
                    @ApiResponse(responseCode = "500",
                            description = "The payload could not be read or saved (e.g. missing product, bad createDateTime). Nothing is sent.",
                            content = @Content(mediaType = JSON,
                                    examples = @ExampleObject(name = "Error", value = ApiExamples.ERROR_500)))
            })
    @PostMapping("/internal/create")
    public ResponseEntity<CreateAlertResponse> createAlert(
            @RequestBody CreateAlertRequest request) {

        return ResponseEntity.ok(
                alertService.createAlert(request)
        );
    }

    @Operation(
            tags = ApiTags.BUTTON,
            summary = "Record a WhatsApp button press",
            description = """
                    **Who calls it:** the Zotoc bot when someone taps a button on a Zotoc alert. On Meta sites the same \
                    logic runs inside the service from the webhook (`POST /whatsapp/webhook`); this endpoint is not used there.

                    **What it changes:** only while the alert is DETECTED (first tap wins): stores the action, who pressed \
                    (`actionSender.name`, phone in `actionSender.empId`, `sessionId` = reply address) and the time; status \
                    ACTION_RECEIVED; the action becomes pending for the plant (see the poll endpoint).

                    `action` is one of `Raise Alarm`, `Skip Defect` (button "Skip 3 days"), `False Defect`. \
                    Skip Defect also sends the skip confirmation to the presser. Any later tap answers IGNORED and changes nothing.

                    No authentication (Zotoc).""",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = ActionRequest.class),
                            examples = {
                                    @ExampleObject(name = "Raise Alarm", value = ApiExamples.ACTION_RAISE),
                                    @ExampleObject(name = "Skip Defect", summary = "Button \"Skip 3 days\"", value = ApiExamples.ACTION_SKIP),
                                    @ExampleObject(name = "False Defect", value = ApiExamples.ACTION_FALSE)
                            })),
            responses = {
                    @ApiResponse(responseCode = "200",
                            description = "SUCCESS: action stored and pending for the plant. IGNORED: the alert already had an action; nothing changed.",
                            content = @Content(mediaType = JSON,
                                    schema = @Schema(implementation = ActionResponse.class),
                                    examples = {
                                            @ExampleObject(name = "SUCCESS", summary = "Raise Alarm / Skip Defect accepted",
                                                    value = ApiExamples.ACTION_SUCCESS),
                                            @ExampleObject(name = "SUCCESS (False Defect)", summary = "False Defect accepted",
                                                    value = ApiExamples.ACTION_SUCCESS_FALSE),
                                            @ExampleObject(name = "IGNORED", summary = "Second tap on the same alert",
                                                    value = ApiExamples.ACTION_IGNORED)
                                    })),
                    @ApiResponse(responseCode = "500", description = DESC_500_UNKNOWN_ALERT,
                            content = @Content(mediaType = JSON,
                                    examples = @ExampleObject(name = "Error", value = ApiExamples.ERROR_500)))
            })
    @PostMapping("/action")
    public ResponseEntity<ActionResponse> action(
            @RequestBody ActionRequest request) {
        log.info("Action Request : {}", request);
        return ResponseEntity.ok(
                alertService.action(request)
        );
    }

    @Operation(
            tags = ApiTags.PLANT,
            summary = "Plant ACK: confirm the action was carried out",
            description = """
                    **Who calls it:** the plant machine, after it has carried out the pending action (Raise Alarm = PLC \
                    alarm for 120 s, so about 2 minutes after the tap; also for Skip and False Defect).

                    The alert is found by `alertId` in the body; `{location}` in the path and `location` in the body are not used.

                    **status SUCCESS:** alert ACTION_COMPLETED, completed time and feedback stored, no longer pending; \
                    the presser gets "action completed" and "alert closed". A repeat SUCCESS ACK answers SUCCESS again.

                    **any other status:** an ACTION_RECEIVED alert becomes ACTION_FAILED (feedback stored, no message sent) \
                    and is no longer pending, so the next poll returns the plant's next action. Answer FAILURE.

                    Missing alertId or status, or unknown alertId: FAILURE, nothing changes.""",
            parameters = @Parameter(name = "location", in = ParameterIn.PATH, required = true,
                    description = "Site name (not used by the service; the alert is found by alertId)",
                    example = "UTCL-Baga", schema = @Schema(type = "string")),
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = RaiseAlarmRequest.class),
                            examples = {
                                    @ExampleObject(name = "SUCCESS ACK", value = ApiExamples.ACK_SUCCESS_REQUEST),
                                    @ExampleObject(name = "FAILURE ACK", value = ApiExamples.ACK_FAILURE_REQUEST)
                            })),
            responses = @ApiResponse(responseCode = "200",
                    description = "SUCCESS: alert closed. FAILURE: failed ACK recorded, or the request was incomplete / alertId unknown.",
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = RaiseAlarmResponse.class),
                            examples = {
                                    @ExampleObject(name = "SUCCESS", summary = "Alert completed (or already completed)",
                                            value = ApiExamples.ACK_SUCCESS),
                                    @ExampleObject(name = "FAILURE", summary = "Plant reported a failure; action closed as ACTION_FAILED",
                                            value = ApiExamples.ACK_FAILURE),
                                    @ExampleObject(name = "FAILURE (unknown alertId)", summary = "alertId missing or unknown; nothing changed",
                                            value = ApiExamples.ACK_FAILURE_UNKNOWN)
                            })))
    @PostMapping("/{location}/raiseAlarm")
    public ResponseEntity<RaiseAlarmResponse> raiseAlarm(
            @RequestBody RaiseAlarmRequest request) {

        return ResponseEntity.ok(
                alertService.raiseAlarm(request)
        );
    }

    @Operation(
            tags = ApiTags.PLANT,
            summary = "Plant poll: next pending action",
            description = """
                    **Who calls it:** the plant machine, about every 3 seconds.

                    **What it returns:** the oldest action of that plant that is still pending (a button was pressed and \
                    the plant has not ACKed yet), ordered by tap time; one at a time. NO_DATA when nothing is pending. \
                    Read-only: polling changes nothing; the action stays pending until the ACK.""",
            responses = @ApiResponse(responseCode = "200",
                    description = "SUCCESS: one pending action. NO_DATA: nothing pending (all other fields null).",
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = PendingRaiseAlarmResponse.class),
                            examples = {
                                    @ExampleObject(name = "SUCCESS", value = ApiExamples.PENDING_SUCCESS),
                                    @ExampleObject(name = "NO_DATA", value = ApiExamples.PENDING_NO_DATA)
                            })))
    @GetMapping("/{product}/{location}/pendingRaiseAlarm")
    public ResponseEntity<PendingRaiseAlarmResponse> pendingAlert(

            @Parameter(description = "Product of the plant", example = "DPC")
            @PathVariable ProductType product,
            @Parameter(description = "Plant / site name, as in the alert's `plant`", example = "UTCL-Baga")
            @PathVariable String location) {

        return ResponseEntity.ok(

                alertService.pendingRaiseAlarm(product,location)

        );

    }

    @Operation(
            tags = ApiTags.ZOTOC,
            summary = "Alert status (Zotoc bot)",
            description = """
                    **Who calls it:** the Zotoc bot, to show an alert's state. Read-only.

                    Conveyor alerts only: for a DPC alert the answer is 200 with an empty body. \
                    Not needed once Zotoc is switched off.""",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Conveyor alert state (DPC: empty body).",
                            content = @Content(mediaType = JSON,
                                    schema = @Schema(implementation = AlertStatusResponse.class),
                                    examples = @ExampleObject(name = "SUCCESS (conveyor)", value = ApiExamples.STATUS_CONVEYOR))),
                    @ApiResponse(responseCode = "500", description = DESC_500_UNKNOWN_ALERT,
                            content = @Content(mediaType = JSON,
                                    examples = @ExampleObject(name = "Error", value = ApiExamples.ERROR_500)))
            })
    @GetMapping("/status")
    public ResponseEntity<AlertStatusResponse> status(
            @Parameter(description = "Alert id from the create answer", example = ApiExamples.ALERT_ID)
            @RequestParam String alertId,
            @Parameter(description = "Asset id (required, not used for the lookup)", example = "205")
            @RequestParam String assetId) {

        ActionStatusRequest request = new ActionStatusRequest();
        request.setAlertId(alertId);
        request.setAssetId(assetId);

        log.info("{}", request);
        log.info("AlertId={}", request.getAlertId());

        return ResponseEntity.ok(alertService.status(request));
    }

    @Operation(
            tags = ApiTags.ZOTOC,
            summary = "Alert details (Zotoc bot)",
            description = """
                    **Who calls it:** the Zotoc bot, to show the defect and the action taken. Read-only.

                    Conveyor alerts only: for a DPC alert the answer is 200 with an empty body. \
                    Not needed once Zotoc is switched off.""",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Conveyor alert details (DPC: empty body).",
                            content = @Content(mediaType = JSON,
                                    schema = @Schema(implementation = AlertDetailsResponse.class),
                                    examples = @ExampleObject(name = "SUCCESS (conveyor)", value = ApiExamples.DETAILS_CONVEYOR))),
                    @ApiResponse(responseCode = "500", description = DESC_500_UNKNOWN_ALERT,
                            content = @Content(mediaType = JSON,
                                    examples = @ExampleObject(name = "Error", value = ApiExamples.ERROR_500)))
            })
    @GetMapping("/details")
    public ResponseEntity<AlertDetailsResponse> details(
            @Parameter(description = "Alert id from the create answer", example = ApiExamples.ALERT_ID)
            @RequestParam String alertId,
            @Parameter(description = "Asset id (required, not used for the lookup)", example = "205")
            @RequestParam String assetId) {

        ActionDetailsRequest request = new ActionDetailsRequest();
        request.setAlertId(alertId);
        request.setAssetId(assetId);

        return ResponseEntity.ok(
                alertService.details(request)
        );
    }

    @Operation(
            tags = ApiTags.ZOTOC,
            summary = "Alert history (Zotoc bot)",
            description = """
                    **Who calls it:** the Zotoc bot, to show when the action was taken and completed. Read-only.

                    Conveyor alerts only: for a DPC alert the answer is 200 with an empty body. \
                    Not needed once Zotoc is switched off.""",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Conveyor alert history (DPC: empty body).",
                            content = @Content(mediaType = JSON,
                                    schema = @Schema(implementation = AlertHistoryResponse.class),
                                    examples = @ExampleObject(name = "SUCCESS (conveyor)", value = ApiExamples.HISTORY_CONVEYOR))),
                    @ApiResponse(responseCode = "500", description = DESC_500_UNKNOWN_ALERT,
                            content = @Content(mediaType = JSON,
                                    examples = @ExampleObject(name = "Error", value = ApiExamples.ERROR_500)))
            })
    @GetMapping("/history")
    public ResponseEntity<AlertHistoryResponse> history(
            @Parameter(description = "Alert id from the create answer", example = ApiExamples.ALERT_ID)
            @RequestParam String alertId,
            @Parameter(description = "Asset id (required, not used for the lookup)", example = "205")
            @RequestParam String assetId) {

        ActionHistoryRequest request = new ActionHistoryRequest();
        request.setAlertId(alertId);
        request.setAssetId(assetId);

        return ResponseEntity.ok(
                alertService.history(request)
        );
    }
}
