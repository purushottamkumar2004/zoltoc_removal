package com.insightzz.alertService.whatsapp.api;

import java.util.List;

/**
 * What happened to one {@link AlertNotifier#send} call (CONTRACTS 6).
 *
 * @param ok         true only when every request was accepted by WhatsApp
 * @param messageIds the WhatsApp message ids (wamid) of the accepted requests, also on partial failure
 * @param error      null when ok; otherwise a readable reason (missing config, HTTP status + Meta error, timeout)
 */
public record SendResult(boolean ok, List<String> messageIds, String error) {

    public SendResult {
        messageIds = messageIds == null ? List.of() : List.copyOf(messageIds);
    }

    public static SendResult success(List<String> messageIds) {
        return new SendResult(true, messageIds, null);
    }

    public static SendResult failure(String error) {
        return new SendResult(false, List.of(), error);
    }

    public static SendResult failure(List<String> messageIds, String error) {
        return new SendResult(false, messageIds, error);
    }
}
