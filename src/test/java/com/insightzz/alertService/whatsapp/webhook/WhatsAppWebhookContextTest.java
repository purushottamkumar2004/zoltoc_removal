package com.insightzz.alertService.whatsapp.webhook;

import com.insightzz.alertService.whatsapp.api.ButtonAction;
import com.insightzz.alertService.whatsapp.api.ButtonActionListener;
import com.insightzz.alertService.whatsapp.config.WhatsAppConfiguration;
import com.insightzz.alertService.whatsapp.config.WhatsAppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static com.insightzz.alertService.whatsapp.webhook.MetaSamplePayloads.ALERT_ID;
import static com.insightzz.alertService.whatsapp.webhook.MetaSamplePayloads.SENDER_NAME;
import static com.insightzz.alertService.whatsapp.webhook.MetaSamplePayloads.SENDER_PHONE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The module as Spring wires it: secrets from environment variables, the real executor, with and
 * without a {@link ButtonActionListener} bean (none exists until F5).
 */
class WhatsAppWebhookContextTest {

    private static final String VERIFY_TOKEN = "env-verify-token";
    private static final String APP_SECRET = "env-app-secret";

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class,
                    HttpMessageConvertersAutoConfiguration.class, WebMvcAutoConfiguration.class))
            .withUserConfiguration(WhatsAppConfiguration.class, WhatsAppWebhookController.class)
            .withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
                    new SystemEnvironmentPropertySource("test-env", Map.of(
                            "WHATSAPP_VERIFY_TOKEN", VERIFY_TOKEN,
                            "WHATSAPP_APP_SECRET", APP_SECRET))));

    @Test
    void secretsBindFromEnvironmentVariablesAndAreNeverPrinted() {
        runner.run(ctx -> {
            WhatsAppProperties p = ctx.getBean(WhatsAppProperties.class);
            assertThat(p.getVerifyToken()).isEqualTo(VERIFY_TOKEN);
            assertThat(p.getAppSecret()).isEqualTo(APP_SECRET);
            assertThat(p.toString()).doesNotContain(VERIFY_TOKEN).doesNotContain(APP_SECRET);
        });
    }

    @Test
    void startsWithNoWhatsAppConfigAtAll() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class,
                        HttpMessageConvertersAutoConfiguration.class, WebMvcAutoConfiguration.class))
                .withUserConfiguration(WhatsAppConfiguration.class, WhatsAppWebhookController.class)
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).build();
                    mvc.perform(get("/whatsapp/webhook").param("hub.mode", "subscribe")
                                    .param("hub.verify_token", "x").param("hub.challenge", "1"))
                            .andExpect(status().isForbidden());
                    String body = MetaSamplePayloads.buttonTap("wamid.C0", "DPC|RAISE|a-1", "Raise Alarm");
                    mvc.perform(post("/whatsapp/webhook").contentType(MediaType.APPLICATION_JSON)
                                    .header("X-Hub-Signature-256", WebhookSignature.sign(bytes(body), "anything"))
                                    .content(body))
                            .andExpect(status().isUnauthorized());
                });
    }

    @Test
    void noListenerBeanStartsAndAnswers200WithoutError() {
        runner.run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx).doesNotHaveBean(ButtonActionListener.class);
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).build();

            mvc.perform(get("/whatsapp/webhook").param("hub.mode", "subscribe")
                            .param("hub.verify_token", VERIFY_TOKEN).param("hub.challenge", "42"))
                    .andExpect(status().isOk())
                    .andExpect(content().string("42"));

            String body = MetaSamplePayloads.buttonTap("wamid.C1", "DPC|RAISE|" + ALERT_ID, "Raise Alarm");
            mvc.perform(post("/whatsapp/webhook").contentType(MediaType.APPLICATION_JSON)
                            .header("X-Hub-Signature-256", WebhookSignature.sign(bytes(body), APP_SECRET))
                            .content(body))
                    .andExpect(status().isOk());

            WebhookEventProcessor processor = ctx.getBean(WebhookEventProcessor.class);
            long deadline = System.currentTimeMillis() + 3000;
            while (processor.seenIds() == 0 && System.currentTimeMillis() < deadline) {
                Thread.sleep(20);
            }
            assertThat(processor.seenIds()).isEqualTo(1);   // processed, logged and dropped
        });
    }

    @Test
    void listenerBeanIsCalledOnceOnTheModuleExecutor() {
        ButtonActionListener listener = mock(ButtonActionListener.class);
        runner.withBean(ButtonActionListener.class, () -> listener).run(ctx -> {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).build();
            String body = MetaSamplePayloads.buttonTap("wamid.C2", "CONVEYOR|FALSE|" + ALERT_ID, "False Defect");

            for (int i = 0; i < 2; i++) {   // Meta retry of the same event
                mvc.perform(post("/whatsapp/webhook").contentType(MediaType.APPLICATION_JSON)
                                .header("X-Hub-Signature-256", WebhookSignature.sign(bytes(body), APP_SECRET))
                                .content(body))
                        .andExpect(status().isOk());
            }

            ButtonAction expected = new ButtonAction(ALERT_ID, "False Defect", SENDER_NAME, SENDER_PHONE);
            verify(listener, timeout(3000).times(1)).onButtonAction(expected);
            verify(listener, after(300).times(1)).onButtonAction(expected);
        });
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }
}
