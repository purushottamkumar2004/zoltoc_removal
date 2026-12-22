package com.insightzz.alertService.config.site;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.insightzz.alertService.client.ZoTokClient;
import com.insightzz.alertService.dto.CreateAlertRequest;
import com.insightzz.alertService.dto.CreateAlertResponse;
import com.insightzz.alertService.dto.RaiseAlarmRequest;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.repository.DpcAlertRepository;
import com.insightzz.alertService.scheduler.DpcAlertReminderScheduler;
import com.insightzz.alertService.service.AlertService;
import com.insightzz.alertService.whatsapp.api.ButtonAction;
import com.insightzz.alertService.whatsapp.api.ButtonActionListener;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * F19a end to end: POST /internal/create down to the request for Meta, with the real beans and an in-memory
 * database. The HTTP call is answered inside the test; nothing leaves the machine.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:site-config-sending;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "alerts.site-config.cache-ttl=1h",   // only evictAll() refreshes here
        "alerts.provider.dpc.UTCL-Baga=META",
        "whatsapp.graph-version=v27.0", "whatsapp.phone-number-id=1", "whatsapp.token=test",
        "whatsapp.templates.dpc.new-alert=props_template",
        "whatsapp.recipients.dpc.utcl-baga=919000000001"
})
class SiteConfigSendingTest {

    static final List<JsonNode> SENT = new CopyOnWriteArrayList<>();

    @TestConfiguration
    static class FakeMeta {
        @Bean
        RestClientCustomizer fakeMeta(ObjectMapper mapper) {
            return b -> b.requestInterceptor((request, body, execution) -> {
                SENT.add(mapper.readTree(body));
                MockClientHttpResponse r = new MockClientHttpResponse(
                        "{\"messages\":[{\"id\":\"wamid.T\"}]}".getBytes(StandardCharsets.UTF_8), HttpStatus.OK);
                r.getHeaders().setContentType(MediaType.APPLICATION_JSON);
                return r;
            });
        }
    }

    @MockitoBean
    ZoTokClient zoTokClient;

    @Autowired
    AlertService alertService;
    @Autowired
    DpcAlertRepository dpcAlerts;
    @Autowired
    AlertSiteRepository sites;
    @Autowired
    AlertContactRepository contacts;
    @Autowired
    AlertSiteContactRepository siteContacts;
    @Autowired
    WhatsAppTemplateRepository templates;
    @Autowired
    SiteConfigService service;
    @Autowired
    ObjectMapper mapper;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    EntityManagerFactory entityManagerFactory;
    @Autowired
    ButtonActionListener buttons;
    @Autowired
    DpcAlertReminderScheduler reminders;

    @BeforeEach
    void clear() {
        SENT.clear();
        service.evictAll();
    }

    private CreateAlertResponse create(String site) {
        CreateAlertRequest r = new CreateAlertRequest();
        r.setProduct(ProductType.DPC);
        r.setProjectLocation(site);
        r.setPayload(mapper.valueToTree(Map.of("assetId", 101, "plant", site, "defectType", "WheelMissing",
                "defectSide", "Left", "wheelCount", 4, "defectImageUrl", "https://example.invalid/d.jpg",
                "createDateTime", "2026-12-22 10:15:00")));
        return alertService.createAlert(r);
    }

    private void contact(Long siteId, String phone, boolean active, boolean linkActive, boolean alerts) {
        AlertContactEntity c = contacts.save(AlertContactEntity.builder().phoneE164(phone).name("x").active(active).build());
        siteContacts.save(AlertSiteContactEntity.builder().siteId(siteId).contactId(c.getId())
                .active(linkActive).receivesAlerts(alerts).build());
    }

    @Test
    void newSiteWorksFromDatabaseRowsAlone() {
        AlertSiteEntity site = sites.save(AlertSiteEntity.builder()
                .productCode("DPC").siteCode("Manighar").provider("META").build());
        contact(site.getId(), "919800000001", true, true, true);
        contact(site.getId(), "919800000002", false, true, true);   // person inactive
        contact(site.getId(), "919800000003", true, false, true);   // no longer at this site
        contact(site.getId(), "919800000004", true, true, false);   // no alerts
        templates.save(WhatsAppTemplateEntity.builder().productCode("DPC").kind("NEW_ALERT").siteId(site.getId())
                .templateName("manighar_alert").language("hi").build());
        service.evictAll();

        create("Manighar");

        assertThat(SENT).hasSize(1);
        assertThat(SENT.get(0).path("to").asText()).isEqualTo("919800000001");
        assertThat(SENT.get(0).at("/template/name").asText()).isEqualTo("manighar_alert");
        assertThat(SENT.get(0).at("/template/language/code").asText()).isEqualTo("hi");
        verifyNoInteractions(zoTokClient);
    }

    /** Create, plant poll, button tap, ACK and reminder: none of them reads the configuration tables. */
    @Test
    void requestPathNeverReadsTheConfigurationTables() {
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();

        String alertId = create("UTCL-Baga").getAlertId();
        alertService.pendingRaiseAlarm(ProductType.DPC, "UTCL-Baga");
        buttons.onButtonAction(new ButtonAction(alertId, ButtonAction.RAISE_ALARM, "Ravi", "919000000001"));
        RaiseAlarmRequest ack = new RaiseAlarmRequest();
        ack.setAlertId(alertId);
        ack.setStatus("SUCCESS");
        alertService.raiseAlarm(ack);
        String due = create("UTCL-Baga").getAlertId();
        jdbc.update("UPDATE dpc_alert SET created_at = ? WHERE alert_id = ?", LocalDateTime.now().minusHours(5), due);
        reminders.resendPendingDpcAlerts();

        assertThat(SENT.size()).isGreaterThanOrEqualTo(5);   // 2 alerts, ACK of the tap, 2 follow-ups
        assertThat(dpcAlerts.findByAlertId(due).orElseThrow().getLastReminderSentAt()).isNotNull();
        assertThat(stats.getQueries()).isNotEmpty().noneMatch(q -> q.contains("config.site")
                || q.matches("(?s).*(AlertSite|AlertContact|AlertProduct|WhatsAppTemplate|WhatsAppAccount).*"));
        for (Class<?> e : List.of(AlertSiteEntity.class, AlertSiteContactEntity.class, WhatsAppTemplateEntity.class)) {
            assertThat(stats.getEntityStatistics(e.getName()).getLoadCount()).as(e.getSimpleName()).isZero();
        }
    }

    /** The configuration can no longer be read: the alert must still be stored and sent. */
    @Test
    @DirtiesContext
    void failedConfigurationReadNeverLosesTheAlert() {
        jdbc.execute("DROP TABLE alert_site");
        service.evictAll();

        CreateAlertResponse response = create("UTCL-Baga");

        assertThat(response.getStatus()).isEqualTo("SUCCESS");
        assertThat(dpcAlerts.findByAlertId(response.getAlertId())).isPresent();
        assertThat(SENT).hasSize(1);
        assertThat(SENT.get(0).path("to").asText()).isEqualTo("919000000001");
        assertThat(SENT.get(0).at("/template/name").asText()).isEqualTo("props_template");
    }
}
