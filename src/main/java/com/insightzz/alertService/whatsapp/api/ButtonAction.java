package com.insightzz.alertService.whatsapp.api;

/**
 * One button press, as the backend's AlertService.action(...) needs it (CONTRACTS 6, 3.2).
 *
 * @param alertId     the alert from the button payload
 * @param action      "Raise Alarm" | "Skip Defect" | "False Defect"
 * @param senderName  WhatsApp profile name of the presser
 * @param senderPhone the presser's phone (digits with country code)
 */
public record ButtonAction(String alertId, String action, String senderName, String senderPhone) {

    public static final String RAISE_ALARM = "Raise Alarm";
    public static final String SKIP_DEFECT = "Skip Defect";
    public static final String FALSE_DEFECT = "False Defect";
}
