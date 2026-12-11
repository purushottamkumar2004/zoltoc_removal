package com.insightzz.alertService.whatsapp.meta;

import com.insightzz.alertService.whatsapp.api.ButtonAction;
import com.insightzz.alertService.whatsapp.api.Notification;
import com.insightzz.alertService.whatsapp.api.NotificationKind;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds Meta Cloud API request bodies (CONTRACTS 7) from a {@link Notification}.
 *
 * <p>Template body parameters, in this fixed order (the approved templates must use the same order;
 * CONTRACTS 9):
 * <pre>
 * DPC, NEW_ALERT and REMINDER (dpc_defect_alert), 5 parameters:
 *   {{1}} plant  {{2}} defectType  {{3}} defectSide  {{4}} wheelNo  {{5}} time
 * DPC, RE_ALERT_AFTER_SKIP (dpc_defect_realert), 7 parameters:
 *   {{1}} plant  {{2}} assetId  {{3}} defectType  {{4}} wheelNo  {{5}} defectSide
 *   {{6}} skippedBy  {{7}} skippedDate
 * CONVEYOR, any alert kind (conveyor_defect_alert):
 *   {{1}} title  {{2}} plant  {{3}} assetId  {{4}} defectType  {{5}} defectSize  {{6}} defectSide
 *   {{7}} defectAlertReason  {{8}} time
 * </pre>
 * Buttons (quick reply, index 0-2): Raise Alarm, Skip 3 days, False Defect, with payloads
 * {@code <PRODUCT>|RAISE|<alertId>}, {@code <PRODUCT>|SKIP|<alertId>}, {@code <PRODUCT>|FALSE|<alertId>} (D-005).
 */
public final class MetaMessages {

    /** Sent in place of a missing value: Meta rejects empty text parameters. */
    static final String MISSING = "-";

    /** Titles: {{1}} of the conveyor template only (the DPC templates have no title since F14). */
    static final String TITLE_NEW = "New defect";
    static final String TITLE_REMINDER = "Reminder, no action yet";
    static final String TITLE_REALERT = "Still detected after skip";

    // ---- DPC follow-up texts (Zotoc wording, F14). One place: a wording change is one line here.
    // %1$s = sender name, %2$s = time; a missing value is sent as "-". WhatsApp: *bold*.

    /** SKIP_CONFIRMED, DPC (two spaces before "By", as Zotoc). */
    static final String DPC_SKIP_CONFIRMED_TEXT =
            "*Alarm Skip Action Performed  By %1$s*\n%2$s\nReturns - if still seen";

    /** ACTION_ACK after a "False Defect" tap. */
    static final String ACTION_ACK_FALSE_DEFECT_TEXT =
            "*Alarm marked false by %1$s*\n%2$s\nSent to the Insightzz Vision Team for Review";

    /** ACTION_ACK after a "Raise Alarm" tap. */
    static final String ACTION_ACK_RAISE_ALARM_TEXT =
            "*Alarm raised by %1$s*\n%2$s";

    /** ACTION_COMPLETED, DPC, action "Raise Alarm" (fixed text, no variables). */
    static final String DPC_RAISE_ALARM_COMPLETED_TEXT =
            "*Alarm raised for 2 minutes*\nAction complete";

    /** Button order in the template; index = position. */
    static final List<String> BUTTON_ACTIONS = List.of("RAISE", "SKIP", "FALSE");

    private MetaMessages() {
    }

    // ---------------------------------------------------------------- template (alerts)

    /** Body parameters in the template's order. */
    public static List<String> templateBodyParameters(Notification n) {
        boolean conveyor = "CONVEYOR".equalsIgnoreCase(n.product());
        if (conveyor) {
            return params(n, title(n.kind()), "plant", "assetId", "defectType", "defectSize",
                    "defectSide", "defectAlertReason", "time");
        }
        if (n.kind() == NotificationKind.RE_ALERT_AFTER_SKIP) {
            return params(n, null, "plant", "assetId", "defectType", "wheelNo", "defectSide",
                    "skippedBy", "skippedDate");
        }
        return params(n, null, "plant", "defectType", "defectSide", "wheelNo", "time");
    }

    /** Quick-reply payloads in button order (index 0, 1, 2). */
    public static List<String> buttonPayloads(String product, String alertId) {
        String p = product == null ? "" : product.toUpperCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String action : BUTTON_ACTIONS) {
            out.add(p + "|" + action + "|" + alertId);
        }
        return out;
    }

    /** A quick-reply payload read back from the webhook (CONTRACTS 8). */
    public record ButtonPayload(String product, String action, String alertId) {
    }

    /**
     * Reverse of {@link #buttonPayloads}: {@code <PRODUCT>|RAISE|SKIP|FALSE|<alertId>} ->
     * product (upper case), action label ({@link ButtonAction#RAISE_ALARM} etc.), alertId.
     * Null for anything else (unknown action, empty product or alertId, wrong shape).
     */
    public static ButtonPayload parseButtonPayload(String payload) {
        if (payload == null) {
            return null;
        }
        String[] parts = payload.trim().split("\\|", 3);
        if (parts.length != 3) {
            return null;
        }
        String product = parts[0].trim().toUpperCase(Locale.ROOT);
        String alertId = parts[2].trim();
        String label = switch (parts[1].trim().toUpperCase(Locale.ROOT)) {
            case "RAISE" -> ButtonAction.RAISE_ALARM;
            case "SKIP" -> ButtonAction.SKIP_DEFECT;
            case "FALSE" -> ButtonAction.FALSE_DEFECT;
            default -> null;
        };
        if (label == null || product.isEmpty() || alertId.isEmpty() || alertId.contains("|")) {
            return null;
        }
        return new ButtonPayload(product, label, alertId);
    }

    public static Map<String, Object> templateMessage(
            String to, String templateName, String language, String imageUrl,
            List<String> bodyParameters, List<String> buttonPayloads) {

        List<Object> components = new ArrayList<>();

        components.add(Map.of(
                "type", "header",
                "parameters", List.of(Map.of("type", "image", "image", Map.of("link", imageUrl)))));

        List<Object> body = new ArrayList<>();
        for (String text : bodyParameters) {
            body.add(Map.of("type", "text", "text", text));
        }
        components.add(Map.of("type", "body", "parameters", body));

        for (int i = 0; i < buttonPayloads.size(); i++) {
            components.add(Map.of(
                    "type", "button",
                    "sub_type", "quick_reply",
                    "index", String.valueOf(i),
                    "parameters", List.of(Map.of("type", "payload", "payload", buttonPayloads.get(i)))));
        }

        Map<String, Object> template = new LinkedHashMap<>();
        template.put("name", templateName);
        template.put("language", Map.of("code", language));
        template.put("components", components);

        Map<String, Object> msg = envelope(to);
        msg.put("type", "template");
        msg.put("template", template);
        return msg;
    }

    // ---------------------------------------------------------------- plain text (follow-ups)

    /**
     * Text for SKIP_CONFIRMED, ACTION_COMPLETED, ALERT_CLOSED, ACTION_ACK from the variables Zotoc gets
     * (CONTRACTS 5). Null when the message cannot be built (ACTION_ACK with an action other than
     * "Raise Alarm" or "False Defect"); the sender then answers ok=false and sends nothing.
     */
    public static String followUpText(Notification n) {
        String product = n.product() == null ? "" : n.product().toUpperCase(Locale.ROOT);
        String senderName = senderName(n);
        StringBuilder sb = new StringBuilder();

        switch (n.kind()) {
            case ACTION_ACK -> {
                String format = actionAckFormat(text(n, "action"));
                if (format == null) {
                    return null;
                }
                return String.format(format, orMissing(senderName), orMissing(text(n, "time")));
            }
            case SKIP_CONFIRMED -> {
                if ("DPC".equals(product)) {
                    return String.format(DPC_SKIP_CONFIRMED_TEXT,
                            orMissing(senderName), orMissing(text(n, "time")));
                }
                sb.append("Skip recorded");
                if (senderName != null) {
                    sb.append(" by ").append(senderName);
                }
                appendIf(sb, " at ", text(n, "time"));
                sb.append('.');
                String back = text(n, "returnTime");
                if (back != null) {
                    sb.append("\nThis defect will alert again after ").append(back).append(" if it is still detected.");
                }
            }
            case ACTION_COMPLETED, ALERT_CLOSED -> {
                if (n.kind() == NotificationKind.ACTION_COMPLETED && "DPC".equals(product)
                        && isAction(text(n, "action"), ButtonAction.RAISE_ALARM)) {
                    return DPC_RAISE_ALARM_COMPLETED_TEXT;
                }
                String status = text(n, "status");
                if (status == null) {
                    status = n.kind() == NotificationKind.ALERT_CLOSED ? "Alert Closed" : "Action Completed";
                }
                sb.append(product.isEmpty() ? "" : product + ": ").append(status);
                line(sb, "Plant", text(n, "plant"));
                line(sb, "Asset ID", text(n, "assetId"));
                line(sb, "Defect", text(n, "defectType"));
                line(sb, "Wheel", text(n, "wheelNo"));
                String action = text(n, "action");
                if (action != null) {
                    line(sb, "Action", senderName == null ? action : action + " by " + senderName);
                }
                line(sb, "Time", text(n, "time"));
                String back = text(n, "returnTime");
                if (back != null) {
                    sb.append("\nReturns ").append(back).append(" if still detected.");
                }
                String alertId = firstNonNull(text(n, "alert_id"), text(n, "alertId"), n.alertId());
                line(sb, "Alert ID", alertId);
            }
            default -> throw new IllegalArgumentException("Not a follow-up kind: " + n.kind());
        }
        return sb.toString();
    }

    public static Map<String, Object> textMessage(String to, String body) {
        Map<String, Object> msg = envelope(to);
        msg.put("type", "text");
        msg.put("text", Map.of("preview_url", false, "body", body));
        return msg;
    }

    // ---------------------------------------------------------------- helpers

    /** Meta wants digits with country code, no '+', spaces or dashes. */
    public static String normalizePhone(String phone) {
        return phone == null ? "" : phone.replaceAll("[^0-9]", "");
    }

    private static Map<String, Object> envelope(String to) {
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("messaging_product", "whatsapp");
        msg.put("recipient_type", "individual");
        msg.put("to", to);
        return msg;
    }

    private static String title(NotificationKind kind) {
        return switch (kind) {
            case REMINDER -> TITLE_REMINDER;
            case RE_ALERT_AFTER_SKIP -> TITLE_REALERT;
            default -> TITLE_NEW;
        };
    }

    private static List<String> params(Notification n, String first, String... keys) {
        List<String> out = new ArrayList<>();
        if (first != null) {
            out.add(first);
        }
        for (String k : keys) {
            String v = text(n, k);
            out.add(v == null ? MISSING : templateSafe(v));
        }
        return out;
    }

    /** Meta rejects template parameters with new lines, tabs or more than 4 spaces in a row. */
    static String templateSafe(String v) {
        String s = v.replaceAll("[\\r\\n\\t]+", " ").replaceAll(" {2,}", " ").trim();
        return s.isEmpty() ? MISSING : s;
    }

    /** Variable as trimmed text; null when missing or blank. */
    static String text(Notification n, String key) {
        Object v = n.variable(key);
        if (v == null) {
            return null;
        }
        String s = String.valueOf(v).trim();
        return s.isEmpty() || "null".equals(s) ? null : s;
    }

    /** Text format for an ACTION_ACK action label (case and spaces ignored); null for any other action. */
    private static String actionAckFormat(String action) {
        if (action == null) {
            return null;
        }
        if (isAction(action, ButtonAction.FALSE_DEFECT)) {
            return ACTION_ACK_FALSE_DEFECT_TEXT;
        }
        if (isAction(action, ButtonAction.RAISE_ALARM)) {
            return ACTION_ACK_RAISE_ALARM_TEXT;
        }
        return null;
    }

    /** Action label equals the expected one, ignoring case and extra spaces. */
    private static boolean isAction(String action, String expected) {
        return action != null && action.trim().replaceAll("\\s+", " ").equalsIgnoreCase(expected);
    }

    private static String orMissing(String v) {
        return v == null ? MISSING : v;
    }

    private static String senderName(Notification n) {
        Object sender = n.variable("actionSender");
        if (sender instanceof Map<?, ?> m) {
            Object name = m.get("name");
            if (name != null && !String.valueOf(name).isBlank()) {
                return String.valueOf(name).trim();
            }
        }
        return text(n, "actionSenderName");
    }

    private static void line(StringBuilder sb, String label, String value) {
        if (value != null) {
            sb.append('\n').append(label).append(": ").append(value);
        }
    }

    private static void appendIf(StringBuilder sb, String prefix, String value) {
        if (value != null) {
            sb.append(prefix).append(value);
        }
    }

    private static String firstNonNull(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return null;
    }
}
