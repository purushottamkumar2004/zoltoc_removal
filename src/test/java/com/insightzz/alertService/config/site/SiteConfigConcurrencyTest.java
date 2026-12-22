package com.insightzz.alertService.config.site;

import com.fasterxml.jackson.databind.JsonNode;
import com.insightzz.alertService.client.ZoTokClient;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.service.notify.AlertProvider;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * F19a, VERIFY 1: more simultaneous alerts than database connections must not freeze the service. Over real HTTP
 * (so with the request's own open session), pool of 10. "Manighar" and "Site-0..2" exist only in the database:
 * without the site configuration they would be ZOTOC without a bot row, and every create would answer 500.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=" + SiteConfigConcurrencyTest.URL,
        "spring.datasource.hikari.maximum-pool-size=10",
        "spring.jpa.hibernate.ddl-auto=update",
        "alerts.site-config.cache-ttl=1s",
        "alerts.provider.dpc.UTCL-Baga=META",
        "whatsapp.graph-version=v27.0", "whatsapp.phone-number-id=1", "whatsapp.token=test",
        "whatsapp.recipients.dpc.utcl-baga=919000000001"
})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@ExtendWith(OutputCaptureExtension.class)
class SiteConfigConcurrencyTest {

    static final String URL = "jdbc:h2:mem:site-config-concurrency;MODE=MySQL;DB_CLOSE_DELAY=-1";
    private static final int CREATES = 30;
    private static final Duration LIMIT = Duration.ofSeconds(2);
    static final AtomicInteger SENT = new AtomicInteger();

    // The rows must be there before the service starts.
    static {
        try (Connection c = DriverManager.getConnection(URL, "sa", ""); Statement s = c.createStatement()) {
            ScriptUtils.executeSqlScript(c, new ClassPathResource("db/migration/V2__site_config.sql"));
            s.execute("INSERT INTO alert_product (code, display_name) VALUES ('DPC', 'DPC')");
            s.execute("INSERT INTO alert_contact (phone_e164) VALUES ('919800000001')");
            s.execute("INSERT INTO whatsapp_template (product_code, kind, template_name) VALUES ('DPC', 'NEW_ALERT', 't')");
            for (String site : List.of("Manighar", "Site-0", "Site-1", "Site-2")) {
                s.execute("INSERT INTO alert_site (product_code, site_code, provider) VALUES ('DPC', '" + site + "', 'META')");
            }
            s.execute("INSERT INTO alert_site_contact (site_id, contact_id) SELECT id, 1 FROM alert_site");
        } catch (SQLException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    @TestConfiguration
    static class FakeMeta {
        @Bean
        RestClientCustomizer fakeMeta() {
            return b -> b.requestInterceptor((request, body, execution) -> {
                SENT.incrementAndGet();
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
    TestRestTemplate http;
    @Autowired
    SiteConfigService service;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        SENT.set(0);
    }

    @Test
    @Order(1)
    void oneDatabaseOnlySiteRightAfterStartup(CapturedOutput log) throws Exception {
        burst(List.of("Manighar"));
        assertThat(log).doesNotContain("read failed");
    }

    @Test
    @Order(2)
    void manySitesAfterABackgroundRefresh(CapturedOutput log) throws Exception {
        jdbc.update("INSERT INTO alert_site (product_code, site_code, provider) VALUES ('DPC', 'Added-Later', 'META')");
        jdbc.update("INSERT INTO alert_site_contact (site_id, contact_id) SELECT id, 1 FROM alert_site WHERE site_code = 'Added-Later'");
        Awaitility.await().atMost(Duration.ofSeconds(10)).pollInterval(Duration.ofMillis(200))
                .until(() -> service.provider(ProductType.DPC, "Added-Later") == AlertProvider.META);

        // Longer than the refresh interval: at least one more refresh lies between the bursts.
        for (int i = 0; i < 2; i++) {
            SENT.set(0);
            Thread.sleep(1200);
            burst(List.of("UTCL-Baga", "Manighar", "Site-0", "Site-1", "Site-2", "Added-Later"));
        }
        assertThat(log).doesNotContain("read failed");
    }

    /** CREATES alerts at the same instant, plus a plant poll: all succeed, all sent, within LIMIT. */
    private void burst(List<String> sites) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(CREATES + 1);
        try {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<ResponseEntity<JsonNode>>> answers = new ArrayList<>();
            for (int i = 0; i < CREATES; i++) {
                String site = sites.get(i % sites.size());
                Map<String, Object> body = Map.of("product", "DPC", "projectLocation", site, "payload", Map.of(
                        "assetId", i, "plant", site, "defectType", "WheelMissing", "defectSide", "Left",
                        "wheelCount", 4, "defectImageUrl", "https://example.invalid/d.jpg",
                        "createDateTime", "2026-12-22 10:15:00"));
                answers.add(pool.submit(() -> {
                    go.await();
                    return http.postForEntity("/api/alerts/internal/create", body, JsonNode.class);
                }));
            }
            answers.add(pool.submit(() -> {
                go.await();
                return http.getForEntity("/api/alerts/DPC/Manighar/pendingRaiseAlarm", JsonNode.class);
            }));

            long start = System.nanoTime();
            go.countDown();
            for (Future<ResponseEntity<JsonNode>> f : answers) {
                assertThat(f.get(90, TimeUnit.SECONDS).getStatusCode()).isEqualTo(HttpStatus.OK);
            }
            Duration took = Duration.ofNanos(System.nanoTime() - start);
            System.out.println("burst took " + took.toMillis() + " ms");
            assertThat(took).isLessThan(LIMIT);
            assertThat(SENT).hasValue(CREATES);
        } finally {
            pool.shutdownNow();
        }
    }
}
