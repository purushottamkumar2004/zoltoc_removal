package com.insightzz.alertService.whatsapp.webhook;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookSignatureTest {

    private static final byte[] BODY = "{\"object\":\"whatsapp_business_account\"}".getBytes(StandardCharsets.UTF_8);

    @Test
    void matchesAKnownHmacSha256Value() {
        // RFC 4231 test case 2: key "Jefe", data "what do ya want for nothing?"
        byte[] data = "what do ya want for nothing?".getBytes(StandardCharsets.UTF_8);
        String expected = "sha256=5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843";

        assertThat(WebhookSignature.sign(data, "Jefe")).isEqualTo(expected);
        assertThat(WebhookSignature.isValid(data, expected, "Jefe")).isTrue();
    }

    @Test
    void rejectsWrongSecretMissingPartsAndBadFormat() {
        String good = WebhookSignature.sign(BODY, "s");

        assertThat(WebhookSignature.isValid(BODY, good, "s")).isTrue();
        assertThat(WebhookSignature.isValid(BODY, good, "t")).isFalse();
        assertThat(WebhookSignature.isValid(BODY, good, null)).isFalse();
        assertThat(WebhookSignature.isValid(BODY, good, "")).isFalse();
        assertThat(WebhookSignature.isValid(BODY, null, "s")).isFalse();
        assertThat(WebhookSignature.isValid(BODY, good.substring(0, good.length() - 1), "s")).isFalse();
        assertThat(WebhookSignature.isValid(BODY, good.substring(0, good.length() - 2) + "zz", "s")).isFalse();
        assertThat(WebhookSignature.isValid(BODY, good.replace("sha256=", "sha1=xx"), "s")).isFalse();
    }
}
