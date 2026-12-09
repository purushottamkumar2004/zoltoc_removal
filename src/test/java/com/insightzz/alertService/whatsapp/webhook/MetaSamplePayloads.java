package com.insightzz.alertService.whatsapp.webhook;

/**
 * Webhook bodies in the shape Meta sends them (Cloud API, field "messages"), kept in Java so the tests
 * stay inside the whatsapp test folder.
 */
final class MetaSamplePayloads {

    static final String SENDER_PHONE = "919800000001";
    static final String SENDER_NAME = "Ravi Kumar";
    static final String ALERT_ID = "0b6c1f5e-1111-2222-3333-444455556666";

    private MetaSamplePayloads() {
    }

    private static String envelope(String value) {
        return """
                {"object":"whatsapp_business_account","entry":[{"id":"102290129340398","changes":[{"value":{\
                "messaging_product":"whatsapp",\
                "metadata":{"display_phone_number":"917391011519","phone_number_id":"106540352242922"},\
                %s},"field":"messages"}]}]}""".formatted(value);
    }

    private static String contacts() {
        return "\"contacts\":[{\"profile\":{\"name\":\"" + SENDER_NAME + "\"},\"wa_id\":\"" + SENDER_PHONE + "\"}]";
    }

    /** Quick-reply tap on a template button (type "button"). */
    static String buttonTap(String messageId, String payload, String buttonText) {
        return envelope(contacts() + ",\"messages\":[{"
                + "\"context\":{\"from\":\"917391011519\",\"id\":\"wamid.TEMPLATE1\"},"
                + "\"from\":\"" + SENDER_PHONE + "\",\"id\":\"" + messageId + "\","
                + "\"timestamp\":\"1733736000\",\"type\":\"button\","
                + "\"button\":{\"payload\":\"" + payload + "\",\"text\":\"" + buttonText + "\"}}]");
    }

    /** Tap on an interactive reply button (type "interactive", button_reply). */
    static String interactiveTap(String messageId, String id, String title) {
        return envelope(contacts() + ",\"messages\":[{"
                + "\"context\":{\"from\":\"917391011519\",\"id\":\"wamid.INTERACTIVE1\"},"
                + "\"from\":\"" + SENDER_PHONE + "\",\"id\":\"" + messageId + "\","
                + "\"timestamp\":\"1733736001\",\"type\":\"interactive\","
                + "\"interactive\":{\"type\":\"button_reply\",\"button_reply\":{\"id\":\"" + id
                + "\",\"title\":\"" + title + "\"}}}]");
    }

    /** Plain text message. */
    static String textMessage(String messageId, String body) {
        return envelope(contacts() + ",\"messages\":[{"
                + "\"from\":\"" + SENDER_PHONE + "\",\"id\":\"" + messageId + "\","
                + "\"timestamp\":\"1733736002\",\"type\":\"text\",\"text\":{\"body\":\"" + body + "\"}}]");
    }

    /** Delivery status only (sent / delivered / read), no messages[]. */
    static String statusOnly(String status) {
        return envelope("\"statuses\":[{\"id\":\"wamid.OUT1\",\"status\":\"" + status + "\","
                + "\"timestamp\":\"1733736003\",\"recipient_id\":\"" + SENDER_PHONE + "\","
                + "\"conversation\":{\"id\":\"c1\",\"origin\":{\"type\":\"utility\"}},"
                + "\"pricing\":{\"billable\":true,\"pricing_model\":\"PMP\",\"category\":\"utility\"}}]");
    }

    /** Two different taps in one delivery. */
    static String twoTaps(String id1, String payload1, String id2, String payload2) {
        return envelope(contacts() + ",\"messages\":["
                + "{\"from\":\"" + SENDER_PHONE + "\",\"id\":\"" + id1 + "\",\"timestamp\":\"1\",\"type\":\"button\","
                + "\"button\":{\"payload\":\"" + payload1 + "\",\"text\":\"x\"}},"
                + "{\"from\":\"" + SENDER_PHONE + "\",\"id\":\"" + id2 + "\",\"timestamp\":\"2\",\"type\":\"button\","
                + "\"button\":{\"payload\":\"" + payload2 + "\",\"text\":\"y\"}}]");
    }
}
