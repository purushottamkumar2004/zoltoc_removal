package com.insightzz.alertService.whatsapp.api;

/**
 * Implemented by the whatsapp module; the backend calls it where it calls ZoTokClient today
 * (CONTRACTS 6, D-010).
 */
public interface AlertNotifier {

    /** Never throws for Meta errors, timeouts or missing config: the result says what happened. */
    SendResult send(Notification n);
}
