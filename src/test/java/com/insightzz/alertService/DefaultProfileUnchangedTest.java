package com.insightzz.alertService;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * F17: adding the local profile (and H2 at runtime scope) must not change the default/production
 * configuration. Reads the real src/main/resources/application.properties.
 */
class DefaultProfileUnchangedTest {

    @Test
    void productionPropertiesPointAtMySqlAndCarryMetaSettings() throws Exception {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(Path.of("src/main/resources/application.properties"))) {
            p.load(in);
        }
        assertThat(p.getProperty("spring.datasource.url")).startsWith("jdbc:mysql:");
        assertThat(p.getProperty("spring.datasource.driver-class-name")).isEqualTo("com.mysql.cj.jdbc.Driver");
        assertThat(p.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("update");
        assertThat(p.getProperty("server.port")).isEqualTo("8097");
        // Nothing local leaks into the default profile
        assertThat(p.stringPropertyNames()).noneMatch(k -> k.startsWith("spring.sql.init"));
        assertThat(p.getProperty("spring.datasource.url")).doesNotContain("h2");
        // Production Meta settings: scheduler off until the switch-over (old service on 8092 still reminds Baga)
        assertThat(p.getProperty("alerts.scheduling.enabled")).isEqualTo("false");
        assertThat(p.getProperty("alerts.provider.dpc.UTCL-Baga")).isEqualTo("META");
        assertThat(p.getProperty("whatsapp.phone-number-id")).isEqualTo("1458340350702465");
        assertThat(p.getProperty("whatsapp.templates.dpc.new-alert")).isEqualTo("dpc_defect_alert");
        assertThat(p.getProperty("whatsapp.recipients.dpc.utcl-baga")).isNotBlank();
        // No local placeholders in production
        assertThat(p.values()).noneMatch(v -> v.toString().contains("LOCAL_TEST_PHONE"));
    }
}
