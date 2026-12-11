package com.insightzz.alertService.whatsapp.api;

/** The WhatsApp messages the alertService sends (CONTRACTS 5, 6). */
public enum NotificationKind {
    /** New defect, to the site's recipient list (template). */
    NEW_ALERT,
    /** DPC: same defect still detected after an earlier skip, to the site's recipient list (template). */
    RE_ALERT_AFTER_SKIP,
    /** DPC: every 4 h while the alert is DETECTED, to the site's recipient list (template). */
    REMINDER,
    /** DPC: confirmation to the person who pressed Skip (plain text, reply window). */
    SKIP_CONFIRMED,
    /** Plant ACK SUCCESS, to the person who pressed (plain text, reply window). */
    ACTION_COMPLETED,
    /** Plant ACK SUCCESS, to the person who pressed (plain text, reply window). */
    ALERT_CLOSED,
    /**
     * Right after a "Raise Alarm" or "False Defect" tap, to the person who pressed (plain text, reply window).
     * Variables: action ("Raise Alarm" | "False Defect"), actionSenderName (or actionSender.name), time.
     */
    ACTION_ACK;

    /** True for the kinds sent as an approved template with the 3 quick-reply buttons. */
    public boolean isAlert() {
        return this == NEW_ALERT || this == RE_ALERT_AFTER_SKIP || this == REMINDER;
    }
}
