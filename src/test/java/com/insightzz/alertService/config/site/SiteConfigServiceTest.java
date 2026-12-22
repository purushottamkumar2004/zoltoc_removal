package com.insightzz.alertService.config.site;

import com.insightzz.alertService.config.site.AlertSiteContactRepository.SiteRecipient;
import com.insightzz.alertService.service.notify.AlertProvider;
import com.insightzz.alertService.service.notify.AlertProviderProperties;
import com.insightzz.alertService.whatsapp.api.AlertRouting.Template;
import com.insightzz.alertService.whatsapp.config.WhatsAppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static com.insightzz.alertService.enums.ProductType.CONVEYOR;
import static com.insightzz.alertService.enums.ProductType.DPC;
import static com.insightzz.alertService.whatsapp.api.NotificationKind.NEW_ALERT;
import static com.insightzz.alertService.whatsapp.api.NotificationKind.REMINDER;
import static com.insightzz.alertService.whatsapp.api.NotificationKind.RE_ALERT_AFTER_SKIP;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** F19a: lookup order, fallback, cache and database failure, with mocked repositories and a fake clock. */
class SiteConfigServiceTest {

    private static final String BAGA = "UTCL-Baga";

    private final AlertSiteRepository sites = mock(AlertSiteRepository.class);
    private final AlertSiteContactRepository contacts = mock(AlertSiteContactRepository.class);
    private final WhatsAppTemplateRepository templates = mock(WhatsAppTemplateRepository.class);
    private final PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
    private final AlertProviderProperties providerProps = new AlertProviderProperties();
    private final WhatsAppProperties whatsAppProps = new WhatsAppProperties();
    private final AtomicLong nanos = new AtomicLong();

    private SiteConfigService service;

    @BeforeEach
    void setUp() {
        providerProps.setProvider(Map.of("dpc", Map.of(BAGA, "META"), "conveyor", Map.of("UTCL-Dhar", "ZOTOC")));
        whatsAppProps.setRecipients(Map.of("dpc", Map.of("utcl-baga", List.of("919000000001"))));
        whatsAppProps.setTemplates(Map.of("dpc", new LinkedHashMap<>(Map.of(
                "new-alert", "props_new", "re-alert-after-skip", "props_realert"))));
        whatsAppProps.setTemplateLanguage("en_US");
        service = new SiteConfigService(sites, contacts, templates, providerProps, whatsAppProps,
                new SiteConfigProperties(), tx, nanos::get);
    }

    private static AlertSiteEntity site(long id, String code, String provider) {
        return AlertSiteEntity.builder().id(id).productCode("DPC").siteCode(code).provider(provider).build();
    }

    private static WhatsAppTemplateEntity template(String kind, String name, Long siteId) {
        return WhatsAppTemplateEntity.builder().productCode("DPC").kind(kind).templateName(name).siteId(siteId).build();
    }

    private void dpcSites(AlertSiteEntity... rows) {
        when(sites.findByProductCodeOrderById("DPC")).thenReturn(List.of(rows));
    }

    private void advance(Duration d) {
        nanos.addAndGet(d.toNanos());
    }

    // ---------------------------------------------------------------- database first, then properties

    @Test
    void databaseWinsOverProperties() {
        dpcSites(site(7, BAGA, "ZOTOC"));
        when(contacts.findRecipients(7L)).thenReturn(List.of(new SiteRecipient("919800000007", true, true, true)));
        when(templates.findActive("DPC", 7L)).thenReturn(List.of(template("NEW_ALERT", "db_new", null)));

        assertThat(service.provider(DPC, BAGA)).isEqualTo(AlertProvider.ZOTOC);
        assertThat(service.recipients("DPC", BAGA, NEW_ALERT)).containsExactly("919800000007");
        assertThat(service.template("DPC", NEW_ALERT, BAGA)).isEqualTo(new Template("db_new", "en"));
    }

    @Test
    void emptyDatabaseAnswersExactlyLikeTheProperties() {
        assertThat(service.provider(DPC, BAGA)).isEqualTo(AlertProvider.META);
        assertThat(service.provider(CONVEYOR, "UTCL-Dhar")).isEqualTo(AlertProvider.ZOTOC);
        assertThat(service.recipients("DPC", BAGA, NEW_ALERT)).containsExactly("919000000001");
        assertThat(service.recipients("DPC", BAGA, REMINDER)).containsExactly("919000000001");
        assertThat(service.template("DPC", NEW_ALERT, BAGA)).isEqualTo(new Template("props_new", "en_US"));
        assertThat(service.template("DPC", RE_ALERT_AFTER_SKIP, BAGA)).isEqualTo(new Template("props_realert", "en_US"));
        assertThat(service.template("DPC", REMINDER, BAGA)).isNull();
    }

    @Test
    void eachMissingValueFallsBackOnItsOwn() {
        dpcSites(site(7, BAGA, "TELEGRAM"));   // unknown provider, no contacts, only one of the templates
        when(templates.findActive("DPC", 7L)).thenReturn(List.of(template("NEW_ALERT", "db_new", null)));

        assertThat(service.provider(DPC, BAGA)).isEqualTo(AlertProvider.META);
        assertThat(service.recipients("DPC", BAGA, NEW_ALERT)).containsExactly("919000000001");
        assertThat(service.template("DPC", NEW_ALERT, BAGA).name()).isEqualTo("db_new");
        assertThat(service.template("DPC", RE_ALERT_AFTER_SKIP, BAGA).name()).isEqualTo("props_realert");
    }

    @Test
    void unknownSiteIsZotocWithoutRecipients() {
        dpcSites(site(7, BAGA, "META"));
        assertThat(service.provider(DPC, "Manighar")).isEqualTo(AlertProvider.ZOTOC);
        assertThat(service.provider(DPC, null)).isEqualTo(AlertProvider.ZOTOC);
        assertThat(service.provider(null, BAGA)).isEqualTo(AlertProvider.ZOTOC);
        assertThat(service.recipients("DPC", "Manighar", NEW_ALERT)).isEmpty();
        assertThat(service.recipients(null, null, NEW_ALERT)).isEmpty();
    }

    // ---------------------------------------------------------------- matching

    @Test
    void siteCodesMatchLikeThePropertyKeys() {
        dpcSites(site(7, "Mani-Ghar", "META"));
        for (String s : List.of("Mani-Ghar", "  mani-ghar ", "MANI_GHAR", "manighar")) {
            assertThat(service.provider(DPC, s)).as(s).isEqualTo(AlertProvider.META);
        }
        verify(sites, times(1)).findByProductCodeOrderById("DPC");   // one cache entry for all spellings
    }

    @Test
    void ofTwoRowsThatDifferOnlyInPunctuationTheExactOneWins() {
        dpcSites(site(1, "Mani_Ghar", "ZOTOC"), site(2, "Mani-Ghar", "META"));
        assertThat(service.provider(DPC, "mani-ghar")).isEqualTo(AlertProvider.META);
    }

    // ---------------------------------------------------------------- templates, recipients

    @Test
    void siteTemplateBeatsTheProductDefaultWhateverTheRowOrder() {
        dpcSites(site(7, BAGA, "META"));
        when(templates.findActive("DPC", 7L)).thenReturn(List.of(
                template("NEW_ALERT", "site_new", 7L), template("NEW_ALERT", "default_new", null),
                template("REALERT_AFTER_SKIP", "default_realert", null), template("REALERT_AFTER_SKIP", "site_realert", 7L)));
        when(templates.findActive("DPC", null)).thenReturn(List.of(template("NEW_ALERT", "default_new", null)));

        assertThat(service.template("DPC", NEW_ALERT, BAGA).name()).isEqualTo("site_new");
        assertThat(service.template("DPC", RE_ALERT_AFTER_SKIP, BAGA).name()).isEqualTo("site_realert");
        assertThat(service.template("DPC", NEW_ALERT, "Manighar").name()).isEqualTo("default_new");
    }

    @Test
    void recipientsFilteredByActiveAndKind() {
        dpcSites(site(7, BAGA, "META"));
        when(contacts.findRecipients(7L)).thenReturn(List.of(
                new SiteRecipient("both", true, true, true),
                new SiteRecipient("alerts-only", true, true, false),
                new SiteRecipient("reminders-only", true, false, true),
                new SiteRecipient("inactive", false, true, true)));

        assertThat(service.recipients("DPC", BAGA, NEW_ALERT)).containsExactly("both", "alerts-only");
        assertThat(service.recipients("DPC", BAGA, RE_ALERT_AFTER_SKIP)).containsExactly("both", "alerts-only");
        assertThat(service.recipients("DPC", BAGA, REMINDER)).containsExactly("both", "reminders-only");
    }

    @Test
    void siteWithContactsNeverFallsBackToThePropertyNumbers() {
        dpcSites(site(7, BAGA, "META"));
        when(contacts.findRecipients(7L)).thenReturn(List.of(new SiteRecipient("alerts-only", true, true, false)));
        assertThat(service.recipients("DPC", BAGA, REMINDER)).isEmpty();
    }

    // ---------------------------------------------------------------- cache

    @Test
    void oneReadWithinTheTtlForAllLookupsThenReloaded() {
        dpcSites(site(7, BAGA, "META"));
        service.provider(DPC, BAGA);
        service.recipients("DPC", BAGA, NEW_ALERT);
        service.template("DPC", NEW_ALERT, BAGA);
        advance(Duration.ofSeconds(59));
        service.provider(DPC, BAGA);
        verify(sites, times(1)).findByProductCodeOrderById("DPC");
        verify(contacts, times(1)).findRecipients(7L);
        verify(templates, times(1)).findActive("DPC", 7L);

        dpcSites(site(7, BAGA, "ZOTOC"));
        advance(Duration.ofSeconds(2));
        assertThat(service.provider(DPC, BAGA)).isEqualTo(AlertProvider.ZOTOC);
        verify(sites, times(2)).findByProductCodeOrderById("DPC");
    }

    @Test
    void unknownSiteIsCachedToo() {
        service.provider(DPC, "Manighar");
        service.provider(DPC, "Manighar");
        verify(sites, times(1)).findByProductCodeOrderById("DPC");
    }

    @Test
    void evictAllReloadsAtOnce() {
        dpcSites(site(7, BAGA, "META"));
        assertThat(service.provider(DPC, BAGA)).isEqualTo(AlertProvider.META);
        dpcSites(site(7, BAGA, "ZOTOC"));
        assertThat(service.provider(DPC, BAGA)).isEqualTo(AlertProvider.META);
        service.evictAll();
        assertThat(service.provider(DPC, BAGA)).isEqualTo(AlertProvider.ZOTOC);
        verify(sites, times(2)).findByProductCodeOrderById("DPC");
    }

    // ---------------------------------------------------------------- database failure

    @Test
    void databaseFailureUsesTheLastValueReadEvenAfterEviction() {
        dpcSites(site(7, "Manighar", "META"));   // only the database knows this site
        when(contacts.findRecipients(7L)).thenReturn(List.of(new SiteRecipient("919800000007", true, true, true)));
        assertThat(service.provider(DPC, "Manighar")).isEqualTo(AlertProvider.META);

        doThrow(new DataAccessResourceFailureException("db down")).when(sites).findByProductCodeOrderById(any());
        advance(Duration.ofMinutes(5));
        assertThat(service.provider(DPC, "Manighar")).isEqualTo(AlertProvider.META);
        service.evictAll();
        assertThat(service.provider(DPC, "Manighar")).isEqualTo(AlertProvider.META);
        assertThat(service.recipients("DPC", "Manighar", NEW_ALERT)).containsExactly("919800000007");

        doReturn(List.of(site(7, "Manighar", "ZOTOC"))).when(sites).findByProductCodeOrderById("DPC");
        advance(Duration.ofSeconds(61));
        assertThat(service.provider(DPC, "Manighar")).isEqualTo(AlertProvider.ZOTOC);   // recovers by itself
    }

    @Test
    void databaseFailureWithNothingReadYetUsesThePropertiesAndAsksOncePerTtl() {
        when(tx.getTransaction(any())).thenThrow(new CannotCreateTransactionException("no connection"));
        assertThat(service.provider(DPC, BAGA)).isEqualTo(AlertProvider.META);
        assertThat(service.recipients("DPC", BAGA, NEW_ALERT)).containsExactly("919000000001");
        assertThat(service.template("DPC", NEW_ALERT, BAGA).name()).isEqualTo("props_new");
        verify(tx, times(1)).getTransaction(any());
    }
}
