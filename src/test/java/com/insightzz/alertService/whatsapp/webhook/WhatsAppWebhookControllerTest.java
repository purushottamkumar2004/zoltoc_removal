package com.insightzz.alertService.whatsapp.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.insightzz.alertService.whatsapp.api.ButtonAction;
import com.insightzz.alertService.whatsapp.api.ButtonActionListener;
import com.insightzz.alertService.whatsapp.config.WhatsAppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;

import static com.insightzz.alertService.whatsapp.webhook.MetaSamplePayloads.ALERT_ID;
import static com.insightzz.alertService.whatsapp.webhook.MetaSamplePayloads.SENDER_NAME;
import static com.insightzz.alertService.whatsapp.webhook.MetaSamplePayloads.SENDER_PHONE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Webhook controller + processor (CONTRACTS 8) with MockMvc and Meta sample payloads. The processor
 * runs on a queue the test drains by hand, so "answer first, process afterwards" is visible.
 */
class WhatsAppWebhookControllerTest {

    private static final String VERIFY_TOKEN = "test-verify-token";
    private static final String APP_SECRET = "test-app-secret";

    private final List<Runnable> queued = new ArrayList<>();
    private final Executor queue = queued::add;

    private ButtonActionListener listener;
    private AtomicReference<ButtonActionListener> currentListener;
    private WhatsAppProperties properties;
    private WebhookEventProcessor processor;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        listener = mock(ButtonActionListener.class);
        currentListener = new AtomicReference<>(listener);
        properties = new WhatsAppProperties();
        properties.setVerifyToken(VERIFY_TOKEN);
        properties.setAppSecret(APP_SECRET);
        processor = new WebhookEventProcessor(queue, currentListener::get, new ObjectMapper());
        mvc = MockMvcBuilders.standaloneSetup(new WhatsAppWebhookController(properties, processor)).build();
    }

    // ------------------------------------------------------------------ GET verification

    @Test
    void verifyAnswersChallengeAsPlainText() throws Exception {
        mvc.perform(get("/whatsapp/webhook")
                        .param("hub.mode", "subscribe")
                        .param("hub.verify_token", VERIFY_TOKEN)
                        .param("hub.challenge", "1158201444"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
                .andExpect(content().string("1158201444"));
    }

    @Test
    void verifyWithWrongTokenIs403() throws Exception {
        mvc.perform(get("/whatsapp/webhook")
                        .param("hub.mode", "subscribe")
                        .param("hub.verify_token", "wrong")
                        .param("hub.challenge", "1158201444"))
                .andExpect(status().isForbidden())
                .andExpect(content().string(""));
    }

    @Test
    void verifyWithWrongModeOrMissingTokenIs403() throws Exception {
        mvc.perform(get("/whatsapp/webhook")
                        .param("hub.mode", "unsubscribe")
                        .param("hub.verify_token", VERIFY_TOKEN)
                        .param("hub.challenge", "1"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/whatsapp/webhook").param("hub.mode", "subscribe").param("hub.challenge", "1"))
                .andExpect(status().isForbidden());
    }

    @Test
    void verifyWithNoConfiguredTokenIs403() throws Exception {
        properties.setVerifyToken(null);
        mvc.perform(get("/whatsapp/webhook")
                        .param("hub.mode", "subscribe")
                        .param("hub.verify_token", "")
                        .param("hub.challenge", "1"))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ POST: valid taps

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "DPC|RAISE,      Raise Alarm,  Raise Alarm",
            "DPC|SKIP,       Skip Defect,  Skip 3 days",
            "CONVEYOR|FALSE, False Defect, False Defect"
    })
    void templateButtonTapCallsListenerOnceWithTheRightValues(String prefix, String action, String text)
            throws Exception {
        String body = MetaSamplePayloads.buttonTap("wamid.TAP-" + action.hashCode(), prefix + "|" + ALERT_ID, text);

        postSigned(body).andExpect(status().isOk());
        verifyNoInteractions(listener);     // answered before any processing
        drain();

        verify(listener, times(1)).onButtonAction(new ButtonAction(ALERT_ID, action, SENDER_NAME, SENDER_PHONE));
    }

    @Test
    void interactiveButtonReplyIsAcceptedToo() throws Exception {
        postSigned(MetaSamplePayloads.interactiveTap("wamid.INT1", "DPC|SKIP|" + ALERT_ID, "Skip 3 days"))
                .andExpect(status().isOk());
        drain();

        verify(listener, times(1)).onButtonAction(
                new ButtonAction(ALERT_ID, ButtonAction.SKIP_DEFECT, SENDER_NAME, SENDER_PHONE));
    }

    @Test
    void twoTapsInOneDeliveryCallTheListenerTwice() throws Exception {
        postSigned(MetaSamplePayloads.twoTaps("wamid.A", "DPC|RAISE|a-1", "wamid.B", "DPC|FALSE|a-2"))
                .andExpect(status().isOk());
        drain();

        verify(listener).onButtonAction(new ButtonAction("a-1", "Raise Alarm", SENDER_NAME, SENDER_PHONE));
        verify(listener).onButtonAction(new ButtonAction("a-2", "False Defect", SENDER_NAME, SENDER_PHONE));
    }

    // ------------------------------------------------------------------ POST: signature

    @Test
    void wrongSignatureIs401AndNothingHappens() throws Exception {
        String body = MetaSamplePayloads.buttonTap("wamid.X1", "DPC|RAISE|" + ALERT_ID, "Raise Alarm");

        mvc.perform(post("/whatsapp/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(WhatsAppWebhookController.SIGNATURE_HEADER,
                                WebhookSignature.sign(bytes(body), "some-other-secret"))
                        .content(body))
                .andExpect(status().isUnauthorized());

        assertThat(queued).isEmpty();
        verifyNoInteractions(listener);
    }

    @Test
    void signatureOfAnotherBodyIs401() throws Exception {
        String signed = MetaSamplePayloads.buttonTap("wamid.X2", "DPC|RAISE|a-1", "Raise Alarm");
        String sent = MetaSamplePayloads.buttonTap("wamid.X2", "DPC|FALSE|a-1", "False Defect");

        mvc.perform(post("/whatsapp/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(WhatsAppWebhookController.SIGNATURE_HEADER, WebhookSignature.sign(bytes(signed), APP_SECRET))
                        .content(sent))
                .andExpect(status().isUnauthorized());

        assertThat(queued).isEmpty();
        verifyNoInteractions(listener);
    }

    @Test
    void missingOrMalformedSignatureIs401() throws Exception {
        String body = MetaSamplePayloads.buttonTap("wamid.X3", "DPC|RAISE|" + ALERT_ID, "Raise Alarm");

        mvc.perform(post("/whatsapp/webhook").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        for (String bad : List.of("", "sha256=", "sha256=zz", "sha1=abc",
                WebhookSignature.sign(bytes(body), APP_SECRET).substring(7))) {
            mvc.perform(post("/whatsapp/webhook")
                            .contentType(MediaType.APPLICATION_JSON)
                            .header(WhatsAppWebhookController.SIGNATURE_HEADER, bad)
                            .content(body))
                    .andExpect(status().isUnauthorized());
        }

        assertThat(queued).isEmpty();
        verifyNoInteractions(listener);
    }

    @Test
    void noConfiguredAppSecretIs401() throws Exception {
        properties.setAppSecret(null);
        String body = MetaSamplePayloads.buttonTap("wamid.X4", "DPC|RAISE|" + ALERT_ID, "Raise Alarm");

        mvc.perform(post("/whatsapp/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(WhatsAppWebhookController.SIGNATURE_HEADER, WebhookSignature.sign(bytes(body), APP_SECRET))
                        .content(body))
                .andExpect(status().isUnauthorized());

        assertThat(queued).isEmpty();
    }

    @Test
    void upperCaseHexSignatureIsAccepted() throws Exception {
        String body = MetaSamplePayloads.buttonTap("wamid.UP", "DPC|RAISE|" + ALERT_ID, "Raise Alarm");
        String sig = "sha256=" + WebhookSignature.sign(bytes(body), APP_SECRET).substring(7).toUpperCase();

        mvc.perform(post("/whatsapp/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(WhatsAppWebhookController.SIGNATURE_HEADER, sig)
                        .content(body))
                .andExpect(status().isOk());
        drain();
        verify(listener, times(1)).onButtonAction(any());
    }

    // ------------------------------------------------------------------ POST: dedupe and non-taps

    @Test
    void sameMessageIdTwiceCallsListenerOnce() throws Exception {
        String body = MetaSamplePayloads.buttonTap("wamid.DUP1", "DPC|RAISE|" + ALERT_ID, "Raise Alarm");

        postSigned(body).andExpect(status().isOk());
        postSigned(body).andExpect(status().isOk());
        drain();

        verify(listener, times(1)).onButtonAction(any());
    }

    @Test
    void statusOnlyPayloadDoesNotCallListener() throws Exception {
        for (String s : List.of("sent", "delivered", "read", "failed")) {
            postSigned(MetaSamplePayloads.statusOnly(s)).andExpect(status().isOk());
        }
        drain();
        verifyNoInteractions(listener);
    }

    @Test
    void textMessageDoesNotCallListener() throws Exception {
        postSigned(MetaSamplePayloads.textMessage("wamid.T1", "DPC|RAISE|" + ALERT_ID)).andExpect(status().isOk());
        drain();
        verifyNoInteractions(listener);
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "Raise Alarm", "DPC|MAYBE|a-1", "DPC|RAISE|", "|RAISE|a-1", "DPC|RAISE", "DPC|RAISE|a-1|extra"
    })
    void unknownPayloadDoesNotCallListener(String payload) throws Exception {
        postSigned(MetaSamplePayloads.buttonTap("wamid.U-" + payload.hashCode(), payload, "x"))
                .andExpect(status().isOk());
        drain();
        verifyNoInteractions(listener);
    }

    @Test
    void notJsonOrOtherObjectIsIgnoredWith200() throws Exception {
        postSigned("not json").andExpect(status().isOk());
        postSigned("{\"object\":\"page\",\"entry\":[]}").andExpect(status().isOk());
        drain();
        verifyNoInteractions(listener);
    }

    @Test
    void noListenerBeanGives200AndNoError() throws Exception {
        currentListener.set(null);

        postSigned(MetaSamplePayloads.buttonTap("wamid.NL1", "DPC|RAISE|" + ALERT_ID, "Raise Alarm"))
                .andExpect(status().isOk());
        drain();   // must not throw

        assertThat(processor.seenIds()).isEqualTo(1);
    }

    @Test
    void listenerFailureIsLoggedNotThrown() throws Exception {
        doThrow(new IllegalStateException("db down")).when(listener).onButtonAction(any());

        postSigned(MetaSamplePayloads.buttonTap("wamid.F1", "DPC|RAISE|" + ALERT_ID, "Raise Alarm"))
                .andExpect(status().isOk());
        drain();

        verify(listener, times(1)).onButtonAction(any());
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions postSigned(String body) throws Exception {
        return mvc.perform(post("/whatsapp/webhook")
                .contentType(MediaType.APPLICATION_JSON)
                .header(WhatsAppWebhookController.SIGNATURE_HEADER, WebhookSignature.sign(bytes(body), APP_SECRET))
                .content(body));
    }

    private void drain() {
        List<Runnable> tasks = new ArrayList<>(queued);
        queued.clear();
        tasks.forEach(Runnable::run);
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }
}
