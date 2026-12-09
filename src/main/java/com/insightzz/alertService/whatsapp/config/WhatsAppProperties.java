package com.insightzz.alertService.whatsapp.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Meta WhatsApp settings (CONTRACTS 10). Every key is optional: with nothing set the app starts and
 * every send answers ok=false ("not configured"), because all sites are still on Zotoc.
 *
 * <pre>
 * whatsapp.graph-version=v23.0
 * whatsapp.phone-number-id=123456789012345
 * whatsapp.template-language=en
 * whatsapp.templates.dpc.new-alert=dpc_defect_alert
 * whatsapp.templates.dpc.reminder=dpc_defect_alert
 * whatsapp.templates.dpc.re-alert-after-skip=dpc_defect_realert
 * whatsapp.templates.conveyor.new-alert=conveyor_defect_alert
 * whatsapp.recipients.dpc.utcl-baga=9198XXXXXXXX,9199XXXXXXXX
 * </pre>
 * The token is never in a file: the environment variable WHATSAPP_TOKEN binds to {@code token}.
 * Likewise for the webhook (CONTRACTS 8): WHATSAPP_VERIFY_TOKEN binds to {@code verifyToken} and
 * WHATSAPP_APP_SECRET to {@code appSecret}. Without them the webhook answers 403 (GET) / 401 (POST).
 * Map keys (product, kind, location) are matched ignoring case and any character that is not a letter
 * or digit, so "UTCL-Baga", "utcl_baga" and "UTCLBAGA" are the same location.
 */
@ConfigurationProperties(prefix = "whatsapp")
public class WhatsAppProperties {

    /** Graph API version, e.g. v23.0. */
    private String graphVersion;

    /** Phone number id of the sending number (Meta app, WhatsApp > API setup). */
    private String phoneNumberId;

    /** System-user token; from the environment variable WHATSAPP_TOKEN only. */
    private String token;

    /** Webhook verify token (GET handshake); from the environment variable WHATSAPP_VERIFY_TOKEN only. */
    private String verifyToken;

    /** Meta app secret, key of the X-Hub-Signature-256 HMAC; from WHATSAPP_APP_SECRET only. */
    private String appSecret;

    /** Language code the templates were approved in. */
    private String templateLanguage = "en";

    private Duration connectTimeout = Duration.ofSeconds(5);

    private Duration readTimeout = Duration.ofSeconds(15);

    /** product -> kind -> template name. */
    private Map<String, Map<String, String>> templates = new LinkedHashMap<>();

    /** product -> location -> phone numbers. */
    private Map<String, Map<String, List<String>>> recipients = new LinkedHashMap<>();

    /** Template name for a product + kind, or null. */
    public String templateFor(String product, String kind) {
        return lookup(lookup(templates, product), kind);
    }

    /** Recipients for a product + location; empty when none. */
    public List<String> recipientsFor(String product, String location) {
        List<String> list = lookup(lookup(recipients, product), location);
        return list == null ? List.of() : list;
    }

    private static String mask(String secret) {
        return secret == null || secret.isBlank() ? "<unset>" : "<set>";
    }

    static String normalize(String key) {
        return key == null ? "" : key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static <V> V lookup(Map<String, V> map, String key) {
        if (map == null || key == null) {
            return null;
        }
        String wanted = normalize(key);
        for (Map.Entry<String, V> e : map.entrySet()) {
            if (normalize(e.getKey()).equals(wanted)) {
                return e.getValue();
            }
        }
        return null;
    }

    public String getGraphVersion() { return graphVersion; }
    public void setGraphVersion(String graphVersion) { this.graphVersion = graphVersion; }
    public String getPhoneNumberId() { return phoneNumberId; }
    public void setPhoneNumberId(String phoneNumberId) { this.phoneNumberId = phoneNumberId; }
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public String getVerifyToken() { return verifyToken; }
    public void setVerifyToken(String verifyToken) { this.verifyToken = verifyToken; }
    public String getAppSecret() { return appSecret; }
    public void setAppSecret(String appSecret) { this.appSecret = appSecret; }
    public String getTemplateLanguage() { return templateLanguage; }
    public void setTemplateLanguage(String templateLanguage) { this.templateLanguage = templateLanguage; }
    public Duration getConnectTimeout() { return connectTimeout; }
    public void setConnectTimeout(Duration connectTimeout) { this.connectTimeout = connectTimeout; }
    public Duration getReadTimeout() { return readTimeout; }
    public void setReadTimeout(Duration readTimeout) { this.readTimeout = readTimeout; }
    public Map<String, Map<String, String>> getTemplates() { return templates; }
    public void setTemplates(Map<String, Map<String, String>> templates) { this.templates = templates; }
    public Map<String, Map<String, List<String>>> getRecipients() { return recipients; }
    public void setRecipients(Map<String, Map<String, List<String>>> recipients) { this.recipients = recipients; }

    @Override
    public String toString() {
        // Never print the token, the verify token or the app secret.
        return "WhatsAppProperties{graphVersion=" + graphVersion + ", phoneNumberId=" + phoneNumberId
                + ", token=" + mask(token) + ", verifyToken=" + mask(verifyToken)
                + ", appSecret=" + mask(appSecret)
                + ", templates=" + templates + ", recipients=" + recipients + "}";
    }
}
