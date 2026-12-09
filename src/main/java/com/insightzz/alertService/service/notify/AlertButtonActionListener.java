package com.insightzz.alertService.service.notify;

import com.insightzz.alertService.dto.ActionRequest;
import com.insightzz.alertService.dto.ActionResponse;
import com.insightzz.alertService.dto.ActionSenderDTO;
import com.insightzz.alertService.service.AlertService;
import com.insightzz.alertService.whatsapp.api.ButtonAction;
import com.insightzz.alertService.whatsapp.api.ButtonActionListener;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * A Meta button tap (from the whatsapp webhook) goes through {@link AlertService#action} exactly like a
 * Zotoc tap on {@code POST /api/alerts/action} (F5, CONTRACTS 3.2, 6).
 * <p>
 * Mapping: sessionId = senderPhone (stored as action_by), actionSender = {name: senderName, empId: senderPhone}.
 * assetId is left empty: no processor reads it from the request; the alert is found by alertId.
 * Never throws: an unknown alertId or any other failure is logged.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AlertButtonActionListener implements ButtonActionListener {

    private final AlertService alertService;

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
        try {
            ActionRequest request = new ActionRequest();
            request.setAlertId(a.alertId());
            request.setAction(a.action());
            request.setSessionId(a.senderPhone());
            request.setActionSender(ActionSenderDTO.builder()
                    .name(a.senderName())
                    .empId(a.senderPhone())
                    .build());

            ActionResponse response = alertService.action(request);

            log.info("Button action | alertId={} | action={} | sender={} | result={} | message={}",
                    a.alertId(), a.action(), a.senderPhone(),
                    response == null ? null : response.getStatus(),
                    response == null ? null : response.getMessage());
            return response;

        } catch (RuntimeException ex) {
            log.error("Button action failed | alertId={} | action={} | sender={}",
                    a.alertId(), a.action(), a.senderPhone(), ex);
            return null;
        }
    }
}
