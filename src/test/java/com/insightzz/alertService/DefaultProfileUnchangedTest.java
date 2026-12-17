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
    void productionPropertiesStillPointAtMySqlWithSchedulingOn() throws Exception {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(Path.of("src/main/resources/application.properties"))) {
            p.load(in);
        }
        assertThat(p.getProperty("spring.datasource.url")).startsWith("jdbc:mysql:");
        assertThat(p.getProperty("spring.datasource.driver-class-name")).isEqualTo("com.mysql.cj.jdbc.Driver");
        assertThat(p.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("update");
        assertThat(p.getProperty("server.port")).isEqualTo("8097");
        // Nothing local leaks into the default profile
        assertThat(p.stringPropertyNames()).noneMatch(k -> k.startsWith("spring.sql.init")
                || k.startsWith("alerts.") || k.startsWith("whatsapp."));
    }
}
