package com.insightzz.alertService.whatsapp.meta;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.insightzz.alertService.whatsapp.api.AlertNotifier;
import com.insightzz.alertService.whatsapp.api.AlertRouting;
import com.insightzz.alertService.whatsapp.api.ButtonAction;
import com.insightzz.alertService.whatsapp.api.Notification;
import com.insightzz.alertService.whatsapp.api.SendResult;
import com.insightzz.alertService.whatsapp.config.PropertiesAlertRouting;
import com.insightzz.alertService.whatsapp.config.WhatsAppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@link AlertNotifier} on Meta's WhatsApp Cloud API (CONTRACTS 6, 7):
 * {@code POST https://graph.facebook.com/<version>/<phone-number-id>/messages}.
 * Alerts go out as template messages, one request per recipient; follow-ups as plain text to the presser.
 * {@link #send} never throws.
 */
public class MetaWhatsAppSender implements AlertNotifier {

    public static final String GRAPH_BASE_URL = "https://graph.facebook.com";

    private static final Logger log = LoggerFactory.getLogger(MetaWhatsAppSender.class);

    private final WhatsAppProperties properties;
    private final AlertRouting routing;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    /** Recipients and templates from the whatsapp.* properties only. */
    public MetaWhatsAppSender(WhatsAppProperties properties, RestClient restClient, ObjectMapper objectMapper) {
        this(properties, new PropertiesAlertRouting(properties), restClient, objectMapper);
    }

    public MetaWhatsAppSender(WhatsAppProperties properties, AlertRouting routing, RestClient restClient,
                              ObjectMapper objectMapper) {
        this.properties = properties;
        this.routing = routing;
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public SendResult send(Notification n) {
        if (n == null) {
            return SendResult.failure("Notification is null");
        }
        try {
            SendResult result = doSend(n);
            if (result.ok()) {
                log.info("WhatsApp {} sent | product={} | location={} | alertId={} | ids={}",
                        n.kind(), n.product(), n.location(), n.alertId(), result.messageIds());
            } else {
                log.warn("WhatsApp {} failed | product={} | location={} | alertId={} | {}",
                        n.kind(), n.product(), n.location(), n.alertId(), result.error());
            }
            return result;
        } catch (RuntimeException ex) {
            // Last guard: send() must never throw.
            log.error("WhatsApp {} failed unexpectedly | alertId={}", n.kind(), n.alertId(), ex);
            return SendResult.failure("Unexpected error: " + ex);
        }
    }

    private SendResult doSend(Notification n) {
        String configError = missingConnectionConfig();
        if (configError != null) {
            return SendResult.failure(configError);
        }
        return n.kind().isAlert() ? sendAlert(n) : sendFollowUp(n);
    }

    private SendResult sendAlert(Notification n) {
        AlertRouting.Template template = routing.template(n.product(), n.kind(), n.location());
        if (template == null) {
            return SendResult.failure("WhatsApp not configured: whatsapp.templates."
                    + key(n.product()) + "." + key(n.kind().name()) + " is not set and whatsapp_template has no row");
        }
        String imageUrl = MetaMessages.text(n, "defectImageUrl");
        if (imageUrl == null) {
            return SendResult.failure("defectImageUrl missing: the alert template needs a header image");
        }
        if (isBlank(n.alertId())) {
            return SendResult.failure("alertId missing: the buttons need it");
        }

        List<String> recipients = recipientsFor(n);
        if (recipients.isEmpty()) {
            return SendResult.failure("WhatsApp not configured: no recipients in alert_site_contact or whatsapp.recipients."
                    + key(n.product()) + "." + key(n.location()));
        }

        List<String> params = MetaMessages.templateBodyParameters(n);
        List<String> payloads = MetaMessages.buttonPayloads(n.product(), n.alertId());

        List<String> ids = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (String to : recipients) {
            Map<String, Object> body = MetaMessages.templateMessage(
                    to, template.name(), template.language(), imageUrl, params, payloads);
            Attempt a = post(body);
            if (a.messageId != null) {
                ids.add(a.messageId);
            } else {
                errors.add(to + ": " + a.error);
            }
        }
        if (errors.isEmpty()) {
            return SendResult.success(ids);
        }
        return SendResult.failure(ids, (recipients.size() - errors.size()) + "/" + recipients.size()
                + " sent; " + String.join("; ", errors));
    }

    private SendResult sendFollowUp(Notification n) {
        String to = MetaMessages.normalizePhone(n.toPhone());
        if (to.isEmpty()) {
            return SendResult.failure("toPhone missing: " + n.kind() + " goes to the person who pressed");
        }
        String text = MetaMessages.followUpText(n);
        if (text == null) {
            return SendResult.failure(n.kind() + ": no text for action '" + MetaMessages.text(n, "action")
                    + "' (expected \"" + ButtonAction.RAISE_ALARM + "\" or \"" + ButtonAction.FALSE_DEFECT + "\")");
        }
        Attempt a = post(MetaMessages.textMessage(to, text));
        return a.messageId != null ? SendResult.success(List.of(a.messageId)) : SendResult.failure(a.error);
    }

    /** toPhone set = only that number; otherwise the site's list. Normalised, blanks and duplicates dropped. */
    private List<String> recipientsFor(Notification n) {
        List<String> raw = !isBlank(n.toPhone())
                ? List.of(n.toPhone())
                : routing.recipients(n.product(), n.location(), n.kind());
        Set<String> out = new LinkedHashSet<>();
        for (String p : raw) {
            String d = MetaMessages.normalizePhone(p);
            if (!d.isEmpty()) {
                out.add(d);
            }
        }
        return new ArrayList<>(out);
    }

    private Attempt post(Map<String, Object> body) {
        String url = GRAPH_BASE_URL + "/" + properties.getGraphVersion().trim()
                + "/" + properties.getPhoneNumberId().trim() + "/messages";
        try {
            String response = restClient.post()
                    .uri(url)
                    .headers(h -> h.setBearerAuth(properties.getToken().trim()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
            String id = messageId(response);
            return id != null ? Attempt.ok(id) : Attempt.failed("No message id in Meta response: " + response);
        } catch (RestClientResponseException ex) {
            return Attempt.failed("HTTP " + ex.getStatusCode().value() + " " + metaError(ex.getResponseBodyAsString()));
        } catch (ResourceAccessException ex) {
            return Attempt.failed("Network error or timeout: " + ex.getMessage());
        } catch (RuntimeException ex) {
            return Attempt.failed("Request failed: " + ex);
        }
    }

    private String messageId(String response) {
        try {
            JsonNode id = objectMapper.readTree(response == null ? "" : response).path("messages").path(0).path("id");
            return id.isTextual() && !id.asText().isBlank() ? id.asText() : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Meta error body: {"error":{"message","type","code","error_subcode","fbtrace_id"}}. */
    private String metaError(String body) {
        try {
            JsonNode err = objectMapper.readTree(body).path("error");
            if (err.isObject()) {
                StringBuilder sb = new StringBuilder();
                sb.append("(code ").append(err.path("code").asText("?"));
                if (err.hasNonNull("error_subcode")) {
                    sb.append("/").append(err.path("error_subcode").asText());
                }
                sb.append(") ").append(err.path("message").asText(""));
                JsonNode details = err.path("error_data").path("details");
                if (details.isTextual()) {
                    sb.append(": ").append(details.asText());
                }
                return sb.toString();
            }
        } catch (Exception ignored) {
            // not JSON: fall through
        }
        return body == null ? "" : body;
    }

    private String missingConnectionConfig() {
        List<String> missing = new ArrayList<>();
        if (isBlank(properties.getGraphVersion())) {
            missing.add("whatsapp.graph-version");
        }
        if (isBlank(properties.getPhoneNumberId())) {
            missing.add("whatsapp.phone-number-id");
        }
        if (isBlank(properties.getToken())) {
            missing.add("WHATSAPP_TOKEN (environment)");
        }
        return missing.isEmpty() ? null : "WhatsApp not configured: " + String.join(", ", missing) + " not set";
    }

    private static String key(String s) {
        return s == null ? "<null>" : s.toLowerCase().replace('_', '-');
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private record Attempt(String messageId, String error) {
        static Attempt ok(String id) {
            return new Attempt(id, null);
        }

        static Attempt failed(String error) {
            return new Attempt(null, error);
        }
    }
}
