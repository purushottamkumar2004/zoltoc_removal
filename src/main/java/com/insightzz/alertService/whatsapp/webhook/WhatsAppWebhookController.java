package com.insightzz.alertService.whatsapp.webhook;

import com.insightzz.alertService.whatsapp.config.WhatsAppProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
 * The OpenAPI annotations (F22) only document the endpoints; behaviour is unchanged.
 */
@Tag(name = "Meta WhatsApp webhook")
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

    @Operation(
            summary = "Webhook verification (Meta handshake)",
            description = """
                    **Who calls it:** Meta, once, when "Verify and save" is pressed for the Callback URL in the Meta app \
                    (field `messages`).

                    **What it does:** answers `hub.challenge` as plain text when `hub.mode=subscribe` and \
                    `hub.verify_token` equals the configured WHATSAPP_VERIFY_TOKEN; otherwise 403. Changes nothing.""",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Verified: the body is the hub.challenge value.",
                            content = @Content(mediaType = MediaType.TEXT_PLAIN_VALUE,
                                    schema = @Schema(type = "string"),
                                    examples = @ExampleObject(name = "challenge", value = "1158201444"))),
                    @ApiResponse(responseCode = "403",
                            description = "Wrong mode, missing or wrong verify token, or WHATSAPP_VERIFY_TOKEN not set. Empty body.",
                            content = @Content)
            })
    @GetMapping(produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> verify(
            @Parameter(description = "Always `subscribe` from Meta", example = "subscribe")
            @RequestParam(name = "hub.mode", required = false) String mode,
            @Parameter(description = "Must equal WHATSAPP_VERIFY_TOKEN", example = "dpc_verify_123")
            @RequestParam(name = "hub.verify_token", required = false) String token,
            @Parameter(description = "Random value Meta expects back", example = "1158201444")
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

    @Operation(
            summary = "Webhook events from Meta (button taps)",
            description = """
                    **Who calls it:** Meta, for every event on the WhatsApp number (button taps, messages, delivery statuses).

                    **What it does:** checks `X-Hub-Signature-256` (HMAC-SHA256 of the raw body with WHATSAPP_APP_SECRET); \
                    a missing or wrong signature answers 401 and nothing happens. A valid request answers 200 at once and is \
                    processed afterwards: a message id already seen is dropped; a tap on an alert button (payload \
                    `<PRODUCT>|<RAISE, SKIP or FALSE>|<alertId>`, e.g. `DPC|RAISE|<alertId>`) is recorded exactly like `POST /api/alerts/action` \
                    (RAISE = Raise Alarm, SKIP = Skip Defect, FALSE = False Defect; sender phone from `from`, name from \
                    `contacts[].profile.name`). Delivery statuses are only logged.

                    "Try it out" answers 401 unless the body is signed with the app secret.""",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Meta webhook body (field `messages`), sent as raw JSON; the signature covers these exact bytes.",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(type = "object"),
                            examples = @ExampleObject(name = "Raise Alarm tap", summary = "Quick-reply tap on a DPC alert",
                                    value = """
                                            {
                                              "object": "whatsapp_business_account",
                                              "entry": [{
                                                "id": "102290129340398",
                                                "changes": [{
                                                  "field": "messages",
                                                  "value": {
                                                    "messaging_product": "whatsapp",
                                                    "metadata": { "display_phone_number": "917391011519", "phone_number_id": "1458340350702465" },
                                                    "contacts": [{ "profile": { "name": "Ravi Kumar" }, "wa_id": "919800000001" }],
                                                    "messages": [{
                                                      "context": { "from": "917391011519", "id": "wamid.TEMPLATE1" },
                                                      "from": "919800000001",
                                                      "id": "wamid.HBgMOTE5ODAwMDAwMDAxFQIAEhggQUJDMTIz",
                                                      "timestamp": "1765809965",
                                                      "type": "button",
                                                      "button": { "payload": "DPC|RAISE|3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34", "text": "Raise Alarm" }
                                                    }]
                                                  }
                                                }]
                                              }]
                                            }"""))),
            responses = {
                    @ApiResponse(responseCode = "200",
                            description = "Signature valid: accepted (processed after the answer; non-WhatsApp bodies are ignored). Empty body.",
                            content = @Content),
                    @ApiResponse(responseCode = "401",
                            description = "Signature missing or wrong, or WHATSAPP_APP_SECRET not set. Nothing happens. Empty body.",
                            content = @Content)
            })
    @PostMapping
    public ResponseEntity<Void> receive(
            @Parameter(description = "`sha256=<hex HMAC-SHA256 of the raw body with the app secret>`",
                    example = "sha256=6f1c0e3b9a...")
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
