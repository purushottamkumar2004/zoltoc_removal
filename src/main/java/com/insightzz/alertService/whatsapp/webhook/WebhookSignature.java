package com.insightzz.alertService.whatsapp.webhook;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Checks Meta's {@code X-Hub-Signature-256} header: {@code "sha256=" + hex(HMAC-SHA256(raw body, app secret))}
 * (CONTRACTS 8). The comparison is constant-time.
 */
public final class WebhookSignature {

    static final String PREFIX = "sha256=";

    private WebhookSignature() {
    }

    /** True only when the secret is set, the header is well formed and it matches the body. */
    public static boolean isValid(byte[] rawBody, String header, String appSecret) {
        if (appSecret == null || appSecret.isEmpty() || header == null || rawBody == null) {
            return false;
        }
        String h = header.trim();
        if (h.length() != PREFIX.length() + 64 || !h.regionMatches(true, 0, PREFIX, 0, PREFIX.length())) {
            return false;
        }
        byte[] given;
        try {
            given = HexFormat.of().parseHex(h.substring(PREFIX.length()));
        } catch (IllegalArgumentException e) {
            return false;
        }
        return MessageDigest.isEqual(hmac(rawBody, appSecret), given);
    }

    /** The header value Meta would send for this body; used by tests and for local tools. */
    public static String sign(byte[] rawBody, String appSecret) {
        return PREFIX + HexFormat.of().formatHex(hmac(rawBody, appSecret));
    }

    private static byte[] hmac(byte[] body, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(body);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 not available", e);
        }
    }
}
