package com.insightzz.alertService.whatsapp.webhook;

import com.insightzz.alertService.whatsapp.config.WhatsAppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Meta WhatsApp webhook (CONTRACTS 8), registered in the Meta app with the field {@code messages}.
 * <ul>
 *   <li>GET: verification handshake; answers {@code hub.challenge} as plain text when
 *       {@code hub.mode=subscribe} and {@code hub.verify_token} equals WHATSAPP_VERIFY_TOKEN; else 403.</li>
 *   <li>POST: the raw body must carry a valid {@code X-Hub-Signature-256} (HMAC-SHA256 with
 *       WHATSAPP_APP_SECRET); else 401 and nothing happens. Valid: 200 at once, events processed afterwards.</li>
 * </ul>
 */
@RestController
@RequestMapping("/whatsapp/webhook")
public class WhatsAppWebhookController {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppWebhookController.class);

    static final String SIGNATURE_HEADER = "X-Hub-Signature-256";

    private final WhatsAppProperties properties;
    private final WebhookEventProcessor processor;

    public WhatsAppWebhookController(WhatsAppProperties properties, WebhookEventProcessor processor) {
        this.properties = properties;
        this.processor = processor;
    }

    @GetMapping(produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> verify(
            @RequestParam(name = "hub.mode", required = false) String mode,
            @RequestParam(name = "hub.verify_token", required = false) String token,
            @RequestParam(name = "hub.challenge", required = false) String challenge) {

        String expected = properties.getVerifyToken();
        if (expected == null || expected.isEmpty()) {
            log.warn("WhatsApp webhook verification refused: WHATSAPP_VERIFY_TOKEN is not set");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (!"subscribe".equals(mode) || token == null || !constantTimeEquals(expected, token)) {
            log.warn("WhatsApp webhook verification refused: mode={} token {}", mode,
                    token == null ? "missing" : "does not match");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        log.info("WhatsApp webhook verified");
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(challenge == null ? "" : challenge);
    }

    @PostMapping
    public ResponseEntity<Void> receive(
            @RequestHeader(name = SIGNATURE_HEADER, required = false) String signature,
            @RequestBody(required = false) byte[] rawBody) {

        byte[] body = rawBody == null ? new byte[0] : rawBody;
        String secret = properties.getAppSecret();
        if (secret == null || secret.isEmpty()) {
            log.warn("WhatsApp webhook POST refused: WHATSAPP_APP_SECRET is not set");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!WebhookSignature.isValid(body, signature, secret)) {
            log.warn("WhatsApp webhook POST refused: signature {} ({} bytes)",
                    signature == null ? "missing" : "invalid", body.length);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        processor.submit(body);
        return ResponseEntity.ok().build();
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
