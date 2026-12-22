package com.insightzz.alertService.config.site;

import com.insightzz.alertService.config.site.AlertSiteContactRepository.SiteRecipient;
import com.insightzz.alertService.service.notify.AlertProvider;
import com.insightzz.alertService.service.notify.AlertProviderProperties;
import com.insightzz.alertService.whatsapp.api.AlertRouting.Template;
import com.insightzz.alertService.whatsapp.config.WhatsAppProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static com.insightzz.alertService.enums.ProductType.CONVEYOR;
import static com.insightzz.alertService.enums.ProductType.DPC;
import static com.insightzz.alertService.whatsapp.api.NotificationKind.NEW_ALERT;
import static com.insightzz.alertService.whatsapp.api.NotificationKind.REMINDER;
import static com.insightzz.alertService.whatsapp.api.NotificationKind.RE_ALERT_AFTER_SKIP;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** F19a: lookup order, fallback, snapshot refresh, database failure and change log, with mocked repositories. */
@ExtendWith(OutputCaptureExtension.class)
class SiteConfigServiceTest {

    private static final String BAGA = "UTCL-Baga";

    private final AlertSiteRepository sites = mock(AlertSiteRepository.class);
    private final AlertSiteContactRepository contacts = mock(AlertSiteContactRepository.class);
    private final WhatsAppTemplateRepository templates = mock(WhatsAppTemplateRepository.class);
    private final PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
    private final AlertProviderProperties providerProps = new AlertProviderProperties();
    private final WhatsAppProperties whatsAppProps = new WhatsAppProperties();

    private SiteConfigService service;

    @BeforeEach
    void setUp() {
        providerProps.setProvider(Map.of("dpc", Map.of(BAGA, "META"), "conveyor", Map.of("UTCL-Dhar", "ZOTOC")));
        whatsAppProps.setRecipients(Map.of("dpc", Map.of("utcl-baga", List.of("919000000001"))));
        whatsAppProps.setTemplates(Map.of("dpc", new LinkedHashMap<>(Map.of(
                "new-alert", "props_new", "re-alert-after-skip", "props_realert"))));
        whatsAppProps.setTemplateLanguage("en_US");
        service = service(Duration.ofHours(1));
    }

    @AfterEach
    void stop() {
        service.stop();
    }

    private SiteConfigService service(Duration interval) {
        SiteConfigProperties p = new SiteConfigProperties();
        p.setCacheTtl(interval);
        return new SiteConfigService(sites, contacts, templates, providerProps, whatsAppProps, p, tx);
    }

    /** The database as it is now becomes the snapshot. */
    private void refresh() {
        service.evictAll();
    }

    private static AlertSiteEntity site(long id, String code, String provider) {
        return AlertSiteEntity.builder().id(id).productCode("DPC").siteCode(code).provider(provider).build();
    }

    private static WhatsAppTemplateEntity template(String kind, String name, Long siteId) {
        return WhatsAppTemplateEntity.builder().productCode("DPC").kind(kind).templateName(name).siteId(siteId).build();
    }

    private void dpcSites(AlertSiteEntity... rows) {
        doReturn(List.of(rows)).when(sites).findAll(any(Sort.class));
    }

    private void contacts(SiteRecipient... rows) {
        when(contacts.findAllRecipients()).thenReturn(List.of(rows));
    }

    private void templates(WhatsAppTemplateEntity... rows) {
        when(templates.findByActiveTrueOrderById()).thenReturn(List.of(rows));
    }

    private void databaseDown() {
        doThrow(new DataAccessResourceFailureException("db down")).when(sites).findAll(any(Sort.class));
    }

    // ---------------------------------------------------------------- database first, then properties

    @Test
    void databaseWinsOverProperties() {
        dpcSites(site(7, BAGA, "ZOTOC"));
        contacts(new SiteRecipient(7L, "919800000007", true, true, true));
        templates(template("NEW_ALERT", "db_new", null));
        refresh();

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
        templates(template("NEW_ALERT", "db_new", null));
        refresh();

        assertThat(service.provider(DPC, BAGA)).isEqualTo(AlertProvider.META);
        assertThat(service.recipients("DPC", BAGA, NEW_ALERT)).containsExactly("919000000001");
        assertThat(service.template("DPC", NEW_ALERT, BAGA).name()).isEqualTo("db_new");
        assertThat(service.template("DPC", RE_ALERT_AFTER_SKIP, BAGA).name()).isEqualTo("props_realert");
    }

    @Test
    void unknownSiteIsZotocWithoutRecipients() {
        dpcSites(site(7, BAGA, "META"));
        refresh();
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
        refresh();
        for (String s : List.of("Mani-Ghar", "  mani-ghar ", "MANI_GHAR", "manighar")) {
            assertThat(service.provider(DPC, s)).as(s).isEqualTo(AlertProvider.META);
        }
    }

    @Test
    void ofTwoRowsThatDifferOnlyInPunctuationTheExactOneWins() {
        dpcSites(site(1, "Mani_Ghar", "ZOTOC"), site(2, "Mani-Ghar", "META"));
        refresh();
        assertThat(service.provider(DPC, "mani-ghar")).isEqualTo(AlertProvider.META);
    }

    // ---------------------------------------------------------------- templates, recipients

    @Test
    void siteTemplateBeatsTheProductDefaultWhateverTheRowOrder() {
        dpcSites(site(7, BAGA, "META"));
        templates(
                template("NEW_ALERT", "site_new", 7L), template("NEW_ALERT", "default_new", null),
                template("REALERT_AFTER_SKIP", "default_realert", null), template("REALERT_AFTER_SKIP", "site_realert", 7L));
        refresh();

        assertThat(service.template("DPC", NEW_ALERT, BAGA).name()).isEqualTo("site_new");
        assertThat(service.template("DPC", RE_ALERT_AFTER_SKIP, BAGA).name()).isEqualTo("site_realert");
        assertThat(service.template("DPC", NEW_ALERT, "Manighar").name()).isEqualTo("default_new");
    }

    @Test
    void recipientsFilteredByActiveAndKind() {
        dpcSites(site(7, BAGA, "META"));
        contacts(
                new SiteRecipient(7L, "both", true, true, true),
                new SiteRecipient(7L, "alerts-only", true, true, false),
                new SiteRecipient(7L, "reminders-only", true, false, true),
                new SiteRecipient(7L, "inactive", false, true, true));
        refresh();

        assertThat(service.recipients("DPC", BAGA, NEW_ALERT)).containsExactly("both", "alerts-only");
        assertThat(service.recipients("DPC", BAGA, RE_ALERT_AFTER_SKIP)).containsExactly("both", "alerts-only");
        assertThat(service.recipients("DPC", BAGA, REMINDER)).containsExactly("both", "reminders-only");
    }

    @Test
    void siteWithContactsNeverFallsBackToThePropertyNumbers(CapturedOutput log) {
        dpcSites(site(7, BAGA, "META"));
        contacts(new SiteRecipient(7L, "alerts-only", true, true, false));
        refresh();
        assertThat(service.recipients("DPC", BAGA, REMINDER)).isEmpty();
        assertThat(log).contains("ERROR").contains("Nobody receives this alert");
    }

    // ---------------------------------------------------------------- snapshot

    @Test
    void lookupsNeverUseTheDatabaseOrATransaction() {
        dpcSites(site(7, BAGA, "META"));
        refresh();
        clearInvocations(sites, contacts, templates, tx);

        for (String s : List.of(BAGA, "Manighar", "UTCL-Dhar")) {
            service.provider(DPC, s);
            service.provider(CONVEYOR, s);
            service.recipients("DPC", s, NEW_ALERT);
            service.recipients("DPC", s, REMINDER);
            service.template("DPC", NEW_ALERT, s);
        }
        verifyNoInteractions(sites, contacts, templates, tx);
    }

    @Test
    void loadedAtStartupThenRefreshedInTheBackgroundOnItsOwnThread() {
        dpcSites(site(7, "Manighar", "META"));
        List<String> threads = new CopyOnWriteArrayList<>();
        when(contacts.findAllRecipients()).then(i -> {
            threads.add(Thread.currentThread().getName());
            return List.of();
        });
        service = service(Duration.ofMillis(50));
        service.start();
        assertThat(service.provider(DPC, "Manighar")).isEqualTo(AlertProvider.META);   // no waiting

        dpcSites(site(7, "Manighar", "ZOTOC"));
        await().atMost(Duration.ofSeconds(5)).until(() -> service.provider(DPC, "Manighar") == AlertProvider.ZOTOC);
        assertThat(threads.subList(1, threads.size())).isNotEmpty().containsOnly("site-config-refresh");
    }

    @Test
    void evictAllRefreshesNow() {
        dpcSites(site(7, BAGA, "META"));
        refresh();
        dpcSites(site(7, BAGA, "ZOTOC"));
        assertThat(service.provider(DPC, BAGA)).isEqualTo(AlertProvider.META);
        service.evictAll();
        assertThat(service.provider(DPC, BAGA)).isEqualTo(AlertProvider.ZOTOC);
    }

    // ---------------------------------------------------------------- database failure

    @Test
    void failedRefreshKeepsTheLastSnapshotAndLogsAWarning(CapturedOutput log) {
        dpcSites(site(7, "Manighar", "META"));   // only the database knows this site
        contacts(new SiteRecipient(7L, "919800000007", true, true, true));
        refresh();

        databaseDown();
        refresh();
        assertThat(service.provider(DPC, "Manighar")).isEqualTo(AlertProvider.META);
        assertThat(service.recipients("DPC", "Manighar", NEW_ALERT)).containsExactly("919800000007");
        assertThat(log).contains("WARN").contains("read failed: using the last configuration read");
    }

    @Test
    void databaseDownAtStartupUsesThePropertiesAndRecoversByItself(CapturedOutput log) {
        when(tx.getTransaction(any())).thenThrow(new CannotCreateTransactionException("no connection"));
        service = service(Duration.ofMillis(50));
        service.start();
        assertThat(service.provider(DPC, BAGA)).isEqualTo(AlertProvider.META);
        assertThat(service.recipients("DPC", BAGA, NEW_ALERT)).containsExactly("919000000001");
        assertThat(service.template("DPC", NEW_ALERT, BAGA).name()).isEqualTo("props_new");
        assertThat(service.provider(DPC, "Manighar")).isEqualTo(AlertProvider.ZOTOC);
        assertThat(log).contains("read failed: using application.properties");

        dpcSites(site(7, "Manighar", "META"));
        doReturn(null).when(tx).getTransaction(any());
        await().atMost(Duration.ofSeconds(5)).until(() -> service.provider(DPC, "Manighar") == AlertProvider.META);
    }

    // ---------------------------------------------------------------- log

    private static long lines(CapturedOutput log, String text) {
        return log.getOut().lines().filter(l -> l.contains(text)).count();
    }

    @Test
    void valueChangeFromTheSameSourceIsLoggedAtTheRefresh(CapturedOutput log) {
        dpcSites(site(7, BAGA, "META"));
        refresh();
        service.provider(DPC, BAGA);
        service.provider(DPC, "utcl baga");
        refresh();
        assertThat(lines(log, "provider from")).isEqualTo(1);   // unchanged: said once

        dpcSites(site(7, BAGA, "ZOTOC"));
        refresh();   // no lookup needed
        assertThat(lines(log, "site=UTCL-Baga | provider from database: ZOTOC (was META from database)")).isEqualTo(1);
        service.provider(DPC, BAGA);
        assertThat(lines(log, "provider from")).isEqualTo(2);
    }

    @Test
    void sourceChangeWithTheSameValueIsLogged(CapturedOutput log) {
        service.provider(DPC, BAGA);
        dpcSites(site(7, BAGA, "META"));
        refresh();
        assertThat(lines(log, "provider from database: META (was META from properties)")).isEqualTo(1);
    }

    @Test
    void recipientAndTemplateChangesAreLoggedWithoutWholePhoneNumbers(CapturedOutput log) {
        dpcSites(site(7, BAGA, "META"));
        contacts(new SiteRecipient(7L, "919800001234", true, true, true));
        templates(template("NEW_ALERT", "t1", null));
        refresh();
        service.recipients("DPC", BAGA, NEW_ALERT);
        service.recipients("DPC", BAGA, REMINDER);
        service.template("DPC", NEW_ALERT, BAGA);

        contacts(new SiteRecipient(7L, "919800005678", true, true, true));
        templates(template("NEW_ALERT", "t2", null));
        refresh();
        assertThat(lines(log, "recipients NEW_ALERT from database: 1 number(s) [*5678] (was 1 number(s) [*1234]")).isEqualTo(1);
        assertThat(lines(log, "template NEW_ALERT from database: t2 (en) (was t1 (en)")).isEqualTo(1);
        assertThat(log).doesNotContain("919800005678");
    }
}
