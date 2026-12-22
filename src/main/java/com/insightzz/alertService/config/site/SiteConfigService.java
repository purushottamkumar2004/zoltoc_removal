package com.insightzz.alertService.config.site;

import com.insightzz.alertService.config.site.AlertSiteContactRepository.SiteRecipient;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.service.notify.AlertProvider;
import com.insightzz.alertService.service.notify.AlertProviderProperties;
import com.insightzz.alertService.whatsapp.api.AlertRouting;
import com.insightzz.alertService.whatsapp.api.NotificationKind;
import com.insightzz.alertService.whatsapp.config.PropertiesAlertRouting;
import com.insightzz.alertService.whatsapp.config.WhatsAppProperties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * The one place that answers how a site is served: provider, recipients, template (F19a, D-023,
 * DATABASE.md 2.7).
 * <p>
 * Each value comes from the database; a value the database does not have comes from application.properties
 * exactly as before F19a ({@code alerts.provider.*}, {@code whatsapp.recipients.*}, {@code whatsapp.templates.*}),
 * so an unknown site is still ZOTOC.
 * <p>
 * <b>Lookups never touch the database.</b> The whole configuration is one immutable snapshot in memory, read at
 * startup and again every {@code alerts.site-config.cache-ttl} on a thread of its own (not Spring's scheduler,
 * which {@code alerts.scheduling.enabled} switches off). A request already holds a database connection; if it
 * needed a second one for the configuration, a burst of alerts would block the whole connection pool.
 * <p>
 * When a read fails, the last snapshot stays in use; before the first successful read the properties answer.
 * The next read is tried after the same interval.
 * <p>
 * Product and site match like the property keys always did: ignoring case and everything that is not a letter
 * or digit.
 */
@Slf4j
@Service
public class SiteConfigService implements AlertRouting {

    private static final String DATABASE = "database";
    private static final String PROPERTIES = "properties";

    /** Far above 300 sites; only stops made-up site names in requests from filling the memory. */
    private static final int MAX_LOGGED = 10_000;

    /**
     * What the database says about one site.
     *
     * @param code       as stored, for two rows that differ only in punctuation
     * @param provider   null = no valid provider in the row
     * @param recipients null = no contact linked to the site
     * @param templates  the site's own templates, by normalized kind
     */
    private record Site(String code, AlertProvider provider, List<SiteRecipient> recipients,
                        Map<String, Template> templates) {
        static final Site UNKNOWN = new Site("", null, null, Map.of());
    }

    /**
     * Everything the database says; replaced as a whole, never changed. All keys are normalized.
     *
     * @param sites    product -> site -> rows (more than one only when they differ just in punctuation)
     * @param defaults product -> kind -> template
     */
    private record Snapshot(Map<String, Map<String, List<Site>>> sites, Map<String, Map<String, Template>> defaults) {
        static final Snapshot EMPTY = new Snapshot(Map.of(), Map.of());

        Site site(String product, String site) {
            List<Site> rows = sites.getOrDefault(normalize(product), Map.of()).getOrDefault(normalize(site), List.of());
            if (rows.size() < 2) {
                return rows.isEmpty() ? Site.UNKNOWN : rows.get(0);
            }
            return rows.stream().filter(s -> s.code().equalsIgnoreCase(site.trim())).findFirst().orElse(rows.get(0));
        }
    }

    /** One value, where it came from, and its text for the log. */
    private record Answer<T>(T value, String source, String shown) {
    }

    /** A question somebody asked. kind is null for the provider. */
    private record Question(String what, String product, String site, NotificationKind kind) {
    }

    private record Logged(String site, Answer<?> answer) {
    }

    private final AlertSiteRepository sites;
    private final AlertSiteContactRepository siteContacts;
    private final WhatsAppTemplateRepository templates;
    private final AlertProviderProperties providerProperties;
    private final WhatsAppProperties whatsAppProperties;
    private final AlertRouting routingProperties;
    private final Duration refreshInterval;
    private final TransactionTemplate readTransaction;

    private volatile Snapshot snapshot = Snapshot.EMPTY;
    private volatile boolean loaded;
    private final ConcurrentMap<Question, Logged> logged = new ConcurrentHashMap<>();

    private final ScheduledExecutorService refresher = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "site-config-refresh");
        t.setDaemon(true);
        return t;
    });

    public SiteConfigService(AlertSiteRepository sites,
                             AlertSiteContactRepository siteContacts,
                             WhatsAppTemplateRepository templates,
                             AlertProviderProperties providerProperties,
                             WhatsAppProperties whatsAppProperties,
                             SiteConfigProperties properties,
                             PlatformTransactionManager transactionManager) {
        this.sites = sites;
        this.siteContacts = siteContacts;
        this.templates = templates;
        this.providerProperties = providerProperties;
        this.whatsAppProperties = whatsAppProperties;
        this.routingProperties = new PropertiesAlertRouting(whatsAppProperties);
        this.refreshInterval = properties.getCacheTtl();
        // One transaction, so the three reads see the same state of the database. Its own one, so a failed read
        // cannot roll back anything of a caller of evictAll().
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.readTransaction.setReadOnly(true);
    }

    /** First read before the web server accepts requests, then one every interval. */
    @PostConstruct
    void start() {
        refresh();
        long nanos = refreshInterval.toNanos();
        refresher.scheduleWithFixedDelay(this::refresh, nanos, nanos, TimeUnit.NANOSECONDS);
    }

    @PreDestroy
    void stop() {
        refresher.shutdownNow();
    }

    // ---------------------------------------------------------------- lookups (memory only)

    /** ZOTOC or META; ZOTOC when neither the database nor the properties know the site. */
    public AlertProvider provider(ProductType product, String site) {
        String name = product == null ? null : product.name();
        Answer<AlertProvider> answer = findProvider(name, site);
        logIfChanged("provider", name, site, null, answer);
        return answer.value();
    }

    /**
     * Phones for an alert kind. As soon as a site has any contact in the database, the database decides alone,
     * even when nobody there receives this kind (logged as an error); the property list is used only for a site
     * without contacts.
     */
    @Override
    public List<String> recipients(String product, String site, NotificationKind kind) {
        Answer<List<String>> answer = findRecipients(product, site, kind);
        logIfChanged("recipients", product, site, kind, answer);
        if (answer.value().isEmpty() && DATABASE.equals(answer.source())) {
            log.error("Nobody receives this alert: the site has contacts, but none is active for {} | product={} | site={}",
                    kind, product, site);
        }
        return answer.value();
    }

    /** The site's own template, else the product's default, else the property; null when none is set. */
    @Override
    public Template template(String product, NotificationKind kind, String site) {
        Answer<Template> answer = findTemplate(product, kind, site);
        logIfChanged("template", product, site, kind, answer);
        return answer.value();
    }

    private Answer<AlertProvider> findProvider(String product, String site) {
        AlertProvider provider = snapshot.site(product, site).provider();
        if (provider != null) {
            return new Answer<>(provider, DATABASE, provider.name());
        }
        AlertProvider fallback = providerProperties.providerFor(
                product == null ? null : ProductType.valueOf(product), site);
        return new Answer<>(fallback, PROPERTIES, fallback.name());
    }

    private Answer<List<String>> findRecipients(String product, String site, NotificationKind kind) {
        List<SiteRecipient> contacts = snapshot.site(product, site).recipients();
        if (contacts == null) {
            List<String> fallback = routingProperties.recipients(product, site, kind);
            return new Answer<>(fallback, PROPERTIES, masked(fallback));
        }
        List<String> phones = contacts.stream()
                .filter(SiteRecipient::active)
                .filter(kind == NotificationKind.REMINDER
                        ? SiteRecipient::receivesReminders : SiteRecipient::receivesAlerts)
                .map(SiteRecipient::phone)
                .toList();
        return new Answer<>(phones, DATABASE, masked(phones));
    }

    private Answer<Template> findTemplate(String product, NotificationKind kind, String site) {
        Snapshot now = snapshot;
        String wanted = normalize(kind.name());
        Template template = now.site(product, site).templates().get(wanted);
        if (template == null) {
            template = now.defaults().getOrDefault(normalize(product), Map.of()).get(wanted);
        }
        String source = DATABASE;
        if (template == null) {
            template = routingProperties.template(product, kind, site);
            source = PROPERTIES;
        }
        return new Answer<>(template, source, template == null ? "none" : template.name() + " (" + template.language() + ")");
    }

    // ---------------------------------------------------------------- refresh

    /**
     * Refresh now, for the admin API: when it returns, lookups see what is committed in the database (or, after a
     * failed read, still the last snapshot). Reads the database on the calling thread, so call it after the
     * commit and never on the way of an alert.
     */
    public void evictAll() {
        refresh();
    }

    /** Never throws: an exception would end the schedule. One at a time, so an older read cannot replace a newer one. */
    private synchronized void refresh() {
        try {
            snapshot = readTransaction.execute(tx -> read());
            loaded = true;
        } catch (Exception ex) {
            if (!refresher.isShutdown()) {
                log.warn("Site configuration read failed: using {}; next try in {} s | {}",
                        loaded ? "the last configuration read" : "application.properties",
                        refreshInterval.toSeconds(), ex.toString());
            }
            return;
        }
        logChanges();
    }

    private Snapshot read() {
        Map<Long, List<SiteRecipient>> recipientsBySite = siteContacts.findAllRecipients().stream()
                .collect(Collectors.groupingBy(SiteRecipient::siteId));

        Map<String, Map<String, Template>> defaults = new HashMap<>();
        Map<Long, Map<String, Template>> overrides = new HashMap<>();
        for (WhatsAppTemplateEntity t : templates.findByActiveTrueOrderById()) {
            if (t.getTemplateName() == null || t.getTemplateName().isBlank()) {
                continue;
            }
            String language = t.getLanguage() == null || t.getLanguage().isBlank()
                    ? whatsAppProperties.getTemplateLanguage() : t.getLanguage().trim();
            Map<String, Template> target = t.getSiteId() == null
                    ? defaults.computeIfAbsent(normalize(t.getProductCode()), k -> new HashMap<>())
                    : overrides.computeIfAbsent(t.getSiteId(), k -> new HashMap<>());
            target.put(normalize(t.getKind()), new Template(t.getTemplateName().trim(), language));
        }

        Map<String, Map<String, List<Site>>> byProduct = new HashMap<>();
        for (AlertSiteEntity s : sites.findAll(Sort.by("id"))) {
            String code = normalize(s.getSiteCode());
            if (code.isEmpty()) {
                continue;
            }
            byProduct.computeIfAbsent(normalize(s.getProductCode()), k -> new HashMap<>())
                    .computeIfAbsent(code, k -> new ArrayList<>())
                    .add(new Site(s.getSiteCode().trim(), parseProvider(s), recipientsBySite.get(s.getId()),
                            overrides.getOrDefault(s.getId(), Map.of())));
        }
        return new Snapshot(byProduct, defaults);
    }

    private static AlertProvider parseProvider(AlertSiteEntity row) {
        String value = row.getProvider();
        try {
            return value == null || value.isBlank() ? null : AlertProvider.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            log.warn("alert_site {} ({} {}) has unknown provider '{}': using application.properties",
                    row.getId(), row.getProductCode(), row.getSiteCode(), value);
            return null;
        }
    }

    /** Same rule as AlertProviderProperties and WhatsAppProperties. */
    private static String normalize(String key) {
        return key == null ? "" : key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    // ---------------------------------------------------------------- log

    /** After a refresh: whatever was asked before and has a new answer now is logged at once, not at the next alert. */
    private void logChanges() {
        logged.forEach((q, last) -> logIfChanged(q.what(), q.product(), last.site(), q.kind(), switch (q.what()) {
            case "provider" -> findProvider(q.product(), last.site());
            case "recipients" -> findRecipients(q.product(), last.site(), q.kind());
            default -> findTemplate(q.product(), q.kind(), last.site());
        }));
    }

    /** One line the first time, and again whenever the value or its source changes. */
    private void logIfChanged(String what, String product, String site, NotificationKind kind, Answer<?> answer) {
        Question question = new Question(what, product, normalize(site), kind);
        Logged last = logged.get(question);
        if (last != null && last.answer().equals(answer)) {
            return;
        }
        if (last == null && logged.size() >= MAX_LOGGED) {
            logged.clear();
        }
        logged.put(question, new Logged(site, answer));
        log.info("Site configuration | product={} | site={} | {}{} from {}: {}{}", product, site, what,
                kind == null ? "" : " " + kind, answer.source(), answer.shown(),
                last == null ? "" : " (was " + last.answer().shown() + " from " + last.answer().source() + ")");
    }

    /** Enough of each number to see who was added or removed, without writing whole numbers to the log. */
    private static String masked(List<String> phones) {
        return phones.size() + " number(s) " + phones.stream()
                .map(p -> "*" + p.substring(Math.max(0, p.length() - 4)))
                .toList();
    }
}
