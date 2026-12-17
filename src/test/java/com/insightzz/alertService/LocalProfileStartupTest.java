package com.insightzz.alertService;

import com.insightzz.alertService.config.SchedulingConfig;
import com.insightzz.alertService.config.ZoTokProperties;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.repository.BotConfigurationRepository;
import com.insightzz.alertService.service.notify.AlertProvider;
import com.insightzz.alertService.service.notify.AlertProviderProperties;
import com.insightzz.alertService.whatsapp.config.WhatsAppProperties;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.io.IOException;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.sql.Connection;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * F17: the real app starts with --spring.profiles.active=local.
 *
 * <p>Unlike the other tests it reads the REAL src/main/resources (production application.properties
 * plus application-local.properties), not the test properties, and nothing is mocked: the real
 * ZoTokClient, Meta sender and webhook are created. It proves the local profile overrides every
 * production value that could reach a real system, and that startup opens no outside connection.
 *
 * <p>Connection guard: a ProxySelector is installed before the context starts. The JDK asks it
 * before every Socket and HttpURLConnection connection (JDBC drivers, RestClient's default factory),
 * so a connection to anything but localhost is recorded.
 */
@SpringBootTest(properties = {
        "spring.config.location=file:src/main/resources/",
        "LOCAL_TEST_PHONE=919000000099"
})
@ActiveProfiles("local")
class LocalProfileStartupTest {

    private static final List<URI> OUTSIDE_CONNECTIONS = new CopyOnWriteArrayList<>();
    private static final ProxySelector ORIGINAL = ProxySelector.getDefault();

    static {
        ProxySelector.setDefault(new ProxySelector() {
            @Override
            public List<Proxy> select(URI uri) {
                String host = uri.getHost();
                boolean local = host == null || host.equals("localhost") || host.startsWith("127.")
                        || host.equals("::1") || host.equals("[::1]");
                if (!local) {
                    OUTSIDE_CONNECTIONS.add(uri);
                }
                return List.of(Proxy.NO_PROXY);
            }

            @Override
            public void connectFailed(URI uri, SocketAddress sa, IOException ioe) {
            }
        });
    }

    @AfterAll
    static void restoreProxySelector() {
        ProxySelector.setDefault(ORIGINAL);
    }

    @Autowired
    ApplicationContext context;

    @Autowired
    Environment environment;

    @Autowired
    DataSource dataSource;

    @Autowired
    ZoTokProperties zoTokProperties;

    @Autowired
    AlertProviderProperties providerProperties;

    @Autowired
    WhatsAppProperties whatsAppProperties;

    @Autowired
    BotConfigurationRepository botConfigurationRepository;

    @Test
    void startsOnInMemoryH2NotTheProductionDatabase() throws Exception {
        assertThat(environment.getProperty("spring.datasource.url"))
                .startsWith("jdbc:h2:mem:alertservice-local");
        try (Connection c = dataSource.getConnection()) {
            assertThat(c.getMetaData().getURL()).startsWith("jdbc:h2:mem:");
        }
        assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("create-drop");
    }

    @Test
    void schedulerOffAndZotocUnreachable() {
        assertThat(context.getBeanNamesForType(SchedulingConfig.class)).isEmpty();
        assertThat(zoTokProperties.getLoginUrl()).startsWith("http://localhost:9/");
        assertThat(zoTokProperties.getMessageUrl()).startsWith("http://localhost:9/");
        assertThat(zoTokProperties.getSignature()).startsWith("local-dummy");
    }

    @Test
    void dpcBagaOnMetaWithTheLocalWhatsAppSettings() {
        assertThat(providerProperties.providerFor(ProductType.DPC, "UTCL-Baga")).isEqualTo(AlertProvider.META);
        assertThat(providerProperties.providerFor(ProductType.CONVEYOR, "UTCL-Dhar")).isEqualTo(AlertProvider.ZOTOC);

        assertThat(whatsAppProperties.getGraphVersion()).isEqualTo("v27.0");
        assertThat(whatsAppProperties.getPhoneNumberId()).isEqualTo("1458340350702465");
        assertThat(whatsAppProperties.templateFor("DPC", "new-alert")).isEqualTo("dpc_defect_alert");
        assertThat(whatsAppProperties.templateFor("DPC", "reminder")).isEqualTo("dpc_defect_alert");
        assertThat(whatsAppProperties.templateFor("DPC", "re-alert-after-skip")).isEqualTo("dpc_defect_realert");
        assertThat(whatsAppProperties.recipientsFor("DPC", "UTCL-Baga")).containsExactly("919000000099");
    }

    @Test
    void botConfigurationSeededForDpcBaga() {
        assertThat(botConfigurationRepository
                .findByProductAndProjectLocationAndActiveTrue(ProductType.DPC, "UTCL-Baga"))
                .hasValueSatisfying(bot -> {
                    assertThat(bot.getPlantName()).isEqualTo("UTCL-Baga");
                    assertThat(bot.getChannelId()).isEqualTo("local-dummy-channel");
                    assertThat(bot.getBotCode()).isEqualTo("local-dummy-bot");
                });
    }

    @Test
    void actuatorExposesHealthOnly() {
        assertThat(environment.getProperty("management.endpoints.web.exposure.include")).isEqualTo("health");
        assertThat(environment.getProperty("server.port")).isEqualTo("8097");
    }

    @Test
    void noOutsideConnectionAtStartup() {
        assertThat(OUTSIDE_CONNECTIONS).isEmpty();
    }
}
