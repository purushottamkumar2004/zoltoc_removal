package com.insightzz.alertService.whatsapp.config;

import com.insightzz.alertService.whatsapp.api.AlertNotifier;
import com.insightzz.alertService.whatsapp.api.Notification;
import com.insightzz.alertService.whatsapp.api.NotificationKind;
import com.insightzz.alertService.whatsapp.api.SendResult;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Config binding and startup with no config (everything still on Zotoc). */
class WhatsAppConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(WhatsAppConfiguration.class);

    @Test
    void startsWithNoWhatsAppConfigAndAnswersNotConfigured() {
        runner.run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx).hasSingleBean(AlertNotifier.class);

            SendResult r = ctx.getBean(AlertNotifier.class).send(new Notification(
                    NotificationKind.NEW_ALERT, "DPC", "UTCL-Baga", "a-1", null, Map.of()));
            assertThat(r.ok()).isFalse();
            assertThat(r.error()).startsWith("WhatsApp not configured");
        });
    }

    @Test
    void bindsKeysAndTokenFromEnvironmentVariable() {
        runner.withPropertyValues(
                        "whatsapp.graph-version=v23.0",
                        "whatsapp.phone-number-id=111222333444555",
                        "whatsapp.templates.dpc.new-alert=dpc_defect_alert",
                        "whatsapp.templates.dpc.re-alert-after-skip=dpc_defect_realert",
                        "whatsapp.recipients.DPC.UTCL-Baga=919800000001,919800000002")
                .withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("test-env",
                                Map.of("WHATSAPP_TOKEN", "env-token"))))
                .run(ctx -> {
                    WhatsAppProperties p = ctx.getBean(WhatsAppProperties.class);
                    assertThat(p.getGraphVersion()).isEqualTo("v23.0");
                    assertThat(p.getPhoneNumberId()).isEqualTo("111222333444555");
                    assertThat(p.getToken()).isEqualTo("env-token");
                    assertThat(p.getTemplateLanguage()).isEqualTo("en");
                    assertThat(p.templateFor("DPC", "NEW_ALERT")).isEqualTo("dpc_defect_alert");
                    assertThat(p.templateFor("DPC", "RE_ALERT_AFTER_SKIP")).isEqualTo("dpc_defect_realert");
                    assertThat(p.templateFor("DPC", "REMINDER")).isNull();
                    assertThat(p.recipientsFor("DPC", "UTCL-Baga"))
                            .isEqualTo(List.of("919800000001", "919800000002"));
                    assertThat(p.recipientsFor("dpc", "utcl_baga")).hasSize(2);
                    assertThat(p.recipientsFor("DPC", "UTCL-Dalla")).isEmpty();
                    assertThat(p.toString()).doesNotContain("env-token");
                });
    }
}
