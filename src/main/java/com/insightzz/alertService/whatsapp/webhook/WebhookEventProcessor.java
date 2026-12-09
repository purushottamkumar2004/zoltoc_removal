package com.insightzz.alertService.whatsapp.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.insightzz.alertService.whatsapp.api.ButtonAction;
import com.insightzz.alertService.whatsapp.api.ButtonActionListener;
import com.insightzz.alertService.whatsapp.meta.MetaMessages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Turns a verified webhook body into {@link ButtonAction}s (CONTRACTS 8). Runs on its own small
 * executor so the controller can answer 200 before any processing happens.
 *
 * <p>Per {@code messages[]} entry: a message id already seen is dropped; type {@code button}
 * ({@code button.payload}, a template quick reply) and type {@code interactive} /
 * {@code button_reply} ({@code button_reply.id}) are parsed with {@link MetaMessages#parseButtonPayload};
 * a valid payload calls the listener once. Text messages, unknown payloads and delivery statuses are
 * only logged. With no {@link ButtonActionListener} bean (before F5) the tap is logged and dropped.
 *
 * <p>Logs never contain the raw body; phone numbers are shortened to their last 4 digits.
 */
public class WebhookEventProcessor implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(WebhookEventProcessor.class);

    static final int SEEN_IDS_CAPACITY = 10_000;

    private final Executor executor;
    private final Supplier<ButtonActionListener> listener;
    private final ObjectMapper objectMapper;
    private final SeenMessageIds seen = new SeenMessageIds(SEEN_IDS_CAPACITY);

    /**
     * @param executor     where {@link #submit} runs the work
     * @param listener     looked up per tap, so a listener bean added later (F5) is found; may give null
     * @param objectMapper JSON parser
     */
    public WebhookEventProcessor(Executor executor, Supplier<ButtonActionListener> listener,
                                 ObjectMapper objectMapper) {
        this.executor = executor;
        this.listener = listener;
        this.objectMapper = objectMapper;
    }

    /** Process the body later, on the executor. Never throws. */
    public void submit(byte[] rawBody) {
        try {
            executor.execute(() -> process(rawBody));
        } catch (RuntimeException e) {
            log.error("WhatsApp webhook: could not queue event: {}", e.toString());
        }
    }

    /** Process the body now, on the calling thread. Never throws. */
    void process(byte[] rawBody) {
        JsonNode root;
        try {
            root = objectMapper.readTree(rawBody);
        } catch (Exception e) {
            log.warn("WhatsApp webhook: body is not JSON ({} bytes), ignored", rawBody == null ? 0 : rawBody.length);
            return;
        }
        if (root == null || !"whatsapp_business_account".equals(root.path("object").asText())) {
            log.info("WhatsApp webhook: object={} ignored", root == null ? null : root.path("object").asText());
            return;
        }
        for (JsonNode entry : root.path("entry")) {
            for (JsonNode change : entry.path("changes")) {
                try {
                    handleChange(change);
                } catch (RuntimeException e) {
                    log.error("WhatsApp webhook: failed to handle a change: {}", e.toString(), e);
                }
            }
        }
    }

    private void handleChange(JsonNode change) {
        String field = change.path("field").asText();
        JsonNode value = change.path("value");
        if (!"messages".equals(field)) {
            log.info("WhatsApp webhook: field={} ignored", field);
            return;
        }
        for (JsonNode status : value.path("statuses")) {
            log.info("WhatsApp status | id={} | status={} | recipient={}",
                    status.path("id").asText(), status.path("status").asText(),
                    maskPhone(status.path("recipient_id").asText()));
        }
        for (JsonNode message : value.path("messages")) {
            handleMessage(message, value.path("contacts"));
        }
    }

    private void handleMessage(JsonNode message, JsonNode contacts) {
        String id = message.path("id").asText("");
        String type = message.path("type").asText("");
        String from = MetaMessages.normalizePhone(message.path("from").asText(""));

        if (!id.isEmpty() && !seen.firstTime(id)) {
            log.info("WhatsApp message id={} already seen, dropped", id);
            return;
        }

        String payload = switch (type) {
            case "button" -> textOrNull(message.path("button").path("payload"));
            case "interactive" -> "button_reply".equals(message.path("interactive").path("type").asText())
                    ? textOrNull(message.path("interactive").path("button_reply").path("id"))
                    : null;
            default -> null;
        };
        if (payload == null) {
            log.info("WhatsApp message id={} type={} from={} is not a button tap, ignored", id, type, maskPhone(from));
            return;
        }

        MetaMessages.ButtonPayload parsed = MetaMessages.parseButtonPayload(payload);
        if (parsed == null) {
            log.warn("WhatsApp message id={} from={} has unknown button payload '{}', ignored",
                    id, maskPhone(from), payload);
            return;
        }

        ButtonAction action = new ButtonAction(parsed.alertId(), parsed.action(), senderName(contacts, from), from);

        ButtonActionListener l = listener.get();
        if (l == null) {
            log.warn("WhatsApp tap id={} | product={} | alertId={} | action={} dropped: no (single) ButtonActionListener bean",
                    id, parsed.product(), parsed.alertId(), parsed.action());
            return;
        }
        log.info("WhatsApp tap id={} | product={} | alertId={} | action={} | from={}",
                id, parsed.product(), parsed.alertId(), parsed.action(), maskPhone(from));
        try {
            l.onButtonAction(action);
        } catch (RuntimeException e) {
            log.error("WhatsApp tap id={} alertId={}: listener failed: {}", id, parsed.alertId(), e.toString(), e);
        }
    }

    /** Profile name of the contact whose wa_id is the sender; else the first contact's; else null. */
    private static String senderName(JsonNode contacts, String from) {
        String first = null;
        for (JsonNode c : contacts) {
            String name = textOrNull(c.path("profile").path("name"));
            if (from.equals(MetaMessages.normalizePhone(c.path("wa_id").asText("")))) {
                return name;
            }
            if (first == null) {
                first = name;
            }
        }
        return first;
    }

    private static String textOrNull(JsonNode n) {
        if (n == null || n.isMissingNode() || n.isNull()) {
            return null;
        }
        String s = n.asText().trim();
        return s.isEmpty() ? null : s;
    }

    static String maskPhone(String phone) {
        if (phone == null || phone.length() <= 4) {
            return phone;
        }
        return "*" + phone.substring(phone.length() - 4);
    }

    int seenIds() {
        return seen.size();
    }

    @Override
    public void close() {
        if (executor instanceof ExecutorService es) {
            es.shutdown();
            try {
                if (!es.awaitTermination(5, TimeUnit.SECONDS)) {
                    es.shutdownNow();
                }
            } catch (InterruptedException e) {
                es.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }
}
