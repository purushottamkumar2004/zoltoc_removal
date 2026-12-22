package com.insightzz.alertService.config.site;

import com.insightzz.alertService.client.ZoTokClient;
import com.insightzz.alertService.service.notify.AlertProvider;
import com.insightzz.alertService.whatsapp.api.AlertRouting.Template;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Properties;

import static com.insightzz.alertService.enums.ProductType.CONVEYOR;
import static com.insightzz.alertService.enums.ProductType.DPC;
import static com.insightzz.alertService.whatsapp.api.NotificationKind.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * F19a: the app starts as in production (Flyway with baseline 1, then ddl-auto=update) on a database that
 * already holds bot_configuration with the three rows of CONTRACTS 13. The only test with Flyway on.
 * No alerts.provider.* or whatsapp.* property is set, so every answer below comes from the seed.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=" + SiteConfigMigrationTest.URL,
        "spring.jpa.hibernate.ddl-auto=update",
        "spring.flyway.enabled=true",
        "spring.flyway.baseline-on-migrate=true",
        "spring.flyway.baseline-version=1"
})
class SiteConfigMigrationTest {

    static final String URL = "jdbc:h2:mem:site-config-migration;MODE=MySQL;DB_CLOSE_DELAY=-1";

    static {
        try (Connection c = DriverManager.getConnection(URL, "sa", ""); Statement s = c.createStatement()) {
            s.execute("""
                    CREATE TABLE bot_configuration (
                        id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                        product VARCHAR(30) NOT NULL, project_location VARCHAR(255) NOT NULL,
                        plant_name VARCHAR(255) NOT NULL, channel_id VARCHAR(255) NOT NULL,
                        bot_code VARCHAR(255) NOT NULL, active TINYINT NOT NULL,
                        created_at TIMESTAMP NULL, updated_at TIMESTAMP NULL)""");
            s.execute("""
                    INSERT INTO bot_configuration (product, project_location, plant_name, channel_id, bot_code, active)
                    VALUES ('CONVEYOR', 'UTCL-Dhar', 'UTCL-Dhar', 'c1', 'BROD18', 1),
                           ('CONVEYOR', 'UTCL-Dalla', 'UTCL-Dalla', 'c2', 'BROD18', 1),
                           ('DPC', 'UTCL-Baga', 'UTCL-Baga', 'c3', 'BROD18', 1)""");
        } catch (SQLException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    @MockitoBean
    ZoTokClient zoTokClient;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    SiteConfigService service;

    @Autowired
    WhatsAppTemplateRepository templates;

    @Test
    void baselineThenV2AndV3() {
        assertThat(jdbc.queryForList("SELECT \"version\" FROM \"flyway_schema_history\" WHERE \"version\" IS NOT NULL AND \"success\" ORDER BY \"installed_rank\"",
                String.class)).containsExactly("1", "2", "3");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bot_configuration", Integer.class)).isEqualTo(3);
    }

    @Test
    void productsAndSitesSeeded() {
        assertThat(jdbc.queryForList("SELECT CONCAT_WS(' ', code, reminder_interval_minutes, realert_after_skip_days) "
                + "FROM alert_product ORDER BY code", String.class)).containsExactly("CONVEYOR", "DPC 240 3");
        assertThat(jdbc.queryForList("SELECT CONCAT_WS(' ', product_code, site_code, display_name, provider, status, version) "
                + "FROM alert_site ORDER BY product_code, site_code", String.class)).containsExactly(
                "CONVEYOR UTCL-Dalla UTCL-Dalla ZOTOC ACTIVE 0",
                "CONVEYOR UTCL-Dhar UTCL-Dhar ZOTOC ACTIVE 0",
                "DPC UTCL-Baga UTCL-Baga META ACTIVE 0");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM alert_contact", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM alert_site_contact", Integer.class)).isZero();
    }

    @Test
    void accountSeededWithTheTokensNameOnly() {
        assertThat(jdbc.queryForList("SELECT CONCAT_WS(' ', phone_number_id, token_key, is_default, active) "
                + "FROM whatsapp_account", String.class)).containsExactly("1458340350702465 whatsapp.token TRUE TRUE");
    }

    @Test
    void templatesSeededWithTheParametersMetaMessagesFills() {
        List<WhatsAppTemplateEntity> rows = templates.findByActiveTrueOrderById();
        assertThat(rows).extracting(t -> t.getKind() + " " + t.getTemplateName() + " " + t.getLanguage() + " " + t.getParamMapping())
                .containsExactly(
                        "NEW_ALERT dpc_defect_alert en [\"plant\",\"defectType\",\"defectSide\",\"wheelNo\",\"time\"]",
                        "REMINDER dpc_defect_alert en [\"plant\",\"defectType\",\"defectSide\",\"wheelNo\",\"time\"]",
                        "REALERT_AFTER_SKIP dpc_defect_realert en [\"plant\",\"assetId\",\"defectType\",\"wheelNo\",\"defectSide\",\"skippedBy\",\"skippedDate\"]");
        assertThat(templates.count()).isEqualTo(3);
    }

    @Test
    void secondProductDefaultForTheSameKindIsRefused() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO whatsapp_template (product_code, kind, template_name) "
                + "VALUES ('DPC', 'NEW_ALERT', 'other')")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void seedAnswersLikeTheServiceDoesToday() {
        assertThat(service.provider(DPC, "UTCL-Baga")).isEqualTo(AlertProvider.META);
        assertThat(service.provider(CONVEYOR, "UTCL-Dhar")).isEqualTo(AlertProvider.ZOTOC);
        assertThat(service.provider(CONVEYOR, "UTCL-Dalla")).isEqualTo(AlertProvider.ZOTOC);
        assertThat(service.template("DPC", NEW_ALERT, "UTCL-Baga")).isEqualTo(new Template("dpc_defect_alert", "en"));
        assertThat(service.template("DPC", REMINDER, "UTCL-Baga")).isEqualTo(new Template("dpc_defect_alert", "en"));
        assertThat(service.template("DPC", RE_ALERT_AFTER_SKIP, "UTCL-Baga")).isEqualTo(new Template("dpc_defect_realert", "en"));
        assertThat(service.template("CONVEYOR", NEW_ALERT, "UTCL-Dhar")).isNull();
    }

    @Test
    void productionPropertiesTurnFlywayOnWithBaselineOne() throws Exception {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(Path.of("src/main/resources/application.properties"))) {
            p.load(in);
        }
        assertThat(p).containsEntry("spring.flyway.enabled", "true")
                .containsEntry("spring.flyway.baseline-on-migrate", "true")
                .containsEntry("spring.flyway.baseline-version", "1")
                .containsEntry("alerts.site-config.cache-ttl", "60s");
    }
}
