package com.insightzz.alertService.service.notify;

import com.insightzz.alertService.dto.ActionRequest;
import com.insightzz.alertService.dto.ActionResponse;
import com.insightzz.alertService.dto.ActionSenderDTO;
import com.insightzz.alertService.entity.AlertMasterEntity;
import com.insightzz.alertService.repository.AlertMasterRepository;
import com.insightzz.alertService.service.AlertService;
import com.insightzz.alertService.whatsapp.api.AlertNotifier;
import com.insightzz.alertService.whatsapp.api.ButtonAction;
import com.insightzz.alertService.whatsapp.api.ButtonActionListener;
import com.insightzz.alertService.whatsapp.api.Notification;
import com.insightzz.alertService.whatsapp.api.NotificationKind;
import com.insightzz.alertService.whatsapp.api.SendResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * A Meta button tap (from the whatsapp webhook) goes through {@link AlertService#action} exactly like a
 * Zotoc tap on {@code POST /api/alerts/action} (F5, CONTRACTS 3.2, 6).
 * <p>
 * Mapping: sessionId = senderPhone (stored as action_by), actionSender = {name: senderName, empId: senderPhone}.
 * assetId is left empty: no processor reads it from the request; the alert is found by alertId.
 * <p>
 * F15: on Meta nobody else confirms a tap (Zotoc's bot did it from the /action answer), so after a tap
 * that was accepted (answer not IGNORED) on "Raise Alarm" or "False Defect", ACTION_ACK goes back to the
 * tapper through {@link AlertNotifier}. "Skip Defect" sends nothing extra (the processor already sends
 * SKIP_CONFIRMED). This class runs only for Meta taps, so the Zotoc path is untouched.
 * <p>
 * Never throws: an unknown alertId, a failed ACTION_ACK or any other failure is logged.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AlertButtonActionListener implements ButtonActionListener {

    static final String IGNORED = "IGNORED";

    /** Same format as the alert and reminder times (DpcAlertProcessor). */
    static final DateTimeFormatter ACK_TIME = DateTimeFormatter.ofPattern("dd MMM h:mm a", Locale.ENGLISH);

    private final AlertService alertService;
    private final AlertNotifier alertNotifier;
    private final AlertMasterRepository alertMasterRepository;

    @Override
    public void onButtonAction(ButtonAction a) {
        handle(a);
    }

    /** Same as {@link #onButtonAction}, returning AlertService's answer (null when it failed). */
    public ActionResponse handle(ButtonAction a) {
        if (a == null) {
            log.warn("Button action ignored: null");
            return null;
        }
        ActionResponse response;
        try {
            ActionRequest request = new ActionRequest();
            request.setAlertId(a.alertId());
            request.setAction(a.action());
            request.setSessionId(a.senderPhone());
            request.setActionSender(ActionSenderDTO.builder()
                    .name(a.senderName())
                    .empId(a.senderPhone())
                    .build());

            response = alertService.action(request);

            log.info("Button action | alertId={} | action={} | sender={} | result={} | message={}",
                    a.alertId(), a.action(), a.senderPhone(),
                    response == null ? null : response.getStatus(),
                    response == null ? null : response.getMessage());

        } catch (RuntimeException ex) {
            log.error("Button action failed | alertId={} | action={} | sender={}",
                    a.alertId(), a.action(), a.senderPhone(), ex);
            return null;
        }

        if (needsAck(a, response)) {
            sendActionAck(a, response);
        }
        return response;
    }

    /** Raise Alarm or False Defect, accepted (answer present and not IGNORED). */
    private static boolean needsAck(ButtonAction a, ActionResponse response) {
        if (response == null || IGNORED.equalsIgnoreCase(response.getStatus())) {
            return false;
        }
        return ButtonAction.RAISE_ALARM.equalsIgnoreCase(a.action())
                || ButtonAction.FALSE_DEFECT.equalsIgnoreCase(a.action());
    }

    /** ACTION_ACK to the tapper; a failure is logged, never thrown (the tap itself is already stored). */
    private void sendActionAck(ButtonAction a, ActionResponse response) {
        try {
            AlertMasterEntity master = alertMasterRepository.findByAlertId(a.alertId()).orElse(null);
            String product = response.getProductType() != null ? response.getProductType()
                    : master == null || master.getProduct() == null ? null : master.getProduct().name();
            String location = master == null ? null : master.getProjectLocation();

            Map<String, Object> vars = new LinkedHashMap<>();
            vars.put("action", a.action());
            vars.put("actionSenderName", a.senderName());
            vars.put("time", LocalDateTime.now().format(ACK_TIME));

            SendResult result = alertNotifier.send(new Notification(
                    NotificationKind.ACTION_ACK, product, location, a.alertId(), a.senderPhone(), vars));

            if (result != null && result.ok()) {
                log.info("ACTION_ACK sent | alertId={} | action={} | to={} | ids={}",
                        a.alertId(), a.action(), a.senderPhone(), result.messageIds());
            } else {
                log.error("ACTION_ACK FAILED | alertId={} | action={} | to={} | error={}",
                        a.alertId(), a.action(), a.senderPhone(),
                        result == null ? "no result" : result.error());
            }
        } catch (RuntimeException ex) {
            log.error("ACTION_ACK threw | alertId={} | action={} | to={}",
                    a.alertId(), a.action(), a.senderPhone(), ex);
        }
    }
}
