package com.insightzz.alertService.config.site;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import com.insightzz.alertService.config.site.AlertSiteContactRepository.SiteRecipient;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.service.notify.AlertProvider;
import com.insightzz.alertService.service.notify.AlertProviderProperties;
import com.insightzz.alertService.whatsapp.api.AlertRouting;
import com.insightzz.alertService.whatsapp.api.NotificationKind;
import com.insightzz.alertService.whatsapp.config.PropertiesAlertRouting;
import com.insightzz.alertService.whatsapp.config.WhatsAppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The one place that answers how a site is served: provider, recipients, template (F19a, D-023,
 * DATABASE.md 2.7).
 * <p>
 * Each value comes from the database; a value the database does not have comes from application.properties
 * exactly as before F19a ({@code alerts.provider.*}, {@code whatsapp.recipients.*}, {@code whatsapp.templates.*}),
 * so an unknown site is still ZOTOC.
 * <p>
 * Cache: everything about one product + site is loaded together and kept for {@code alerts.site-config.cache-ttl}.
 * When the load fails, the last good value is used, else the properties; that answer is kept for the same time,
 * so a database that is down is not asked again on every alert. No method throws because of the database.
 * <p>
 * Product and site match like the property keys always did: ignoring case and everything that is not a letter
 * or digit.
 */
@Slf4j
@Service
public class SiteConfigService implements AlertRouting {

    /** Far above 300 sites; only stops made-up site names in requests from filling the memory. */
    private static final int MAX_ENTRIES = 10_000;

    private record Key(String product, String site) {
    }

    /**
     * What the database says about one product + site; never holds entities.
     *
     * @param provider   null = no site row, or no valid provider in it
     * @param recipients null = no site row, or no contact linked to it
     * @param templates  by normalized kind; the site's override already placed over the product's default
     */
    private record SiteConfig(AlertProvider provider, List<SiteRecipient> recipients, Map<String, Template> templates) {
        static final SiteConfig EMPTY = new SiteConfig(null, null, Map.of());
    }

    private final AlertSiteRepository sites;
    private final AlertSiteContactRepository siteContacts;
    private final WhatsAppTemplateRepository templates;
    private final AlertProviderProperties providerProperties;
    private final WhatsAppProperties whatsAppProperties;
    private final AlertRouting routingProperties;
    private final TransactionTemplate ownTransaction;

    private final Cache<Key, SiteConfig> cache;
    private final Cache<Key, SiteConfig> lastGood = Caffeine.newBuilder().maximumSize(MAX_ENTRIES).build();
    /** Source last logged per product, site and value. */
    private final Cache<String, String> loggedSource = Caffeine.newBuilder().maximumSize(MAX_ENTRIES).build();

    @Autowired
    public SiteConfigService(AlertSiteRepository sites,
                             AlertSiteContactRepository siteContacts,
                             WhatsAppTemplateRepository templates,
                             AlertProviderProperties providerProperties,
                             WhatsAppProperties whatsAppProperties,
                             SiteConfigProperties properties,
                             PlatformTransactionManager transactionManager) {
        this(sites, siteContacts, templates, providerProperties, whatsAppProperties, properties,
                transactionManager, Ticker.systemTicker());
    }

    SiteConfigService(AlertSiteRepository sites,
                      AlertSiteContactRepository siteContacts,
                      WhatsAppTemplateRepository templates,
                      AlertProviderProperties providerProperties,
                      WhatsAppProperties whatsAppProperties,
                      SiteConfigProperties properties,
                      PlatformTransactionManager transactionManager,
                      Ticker ticker) {
        this.sites = sites;
        this.siteContacts = siteContacts;
        this.templates = templates;
        this.providerProperties = providerProperties;
        this.whatsAppProperties = whatsAppProperties;
        this.routingProperties = new PropertiesAlertRouting(whatsAppProperties);
        // Alerts are created inside a transaction. A failed read that joined it would mark it rollback-only and
        // lose the alert, so the configuration is always read in a transaction of its own.
        this.ownTransaction = new TransactionTemplate(transactionManager);
        this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.ownTransaction.setReadOnly(true);
        this.cache = Caffeine.newBuilder()
                .maximumSize(MAX_ENTRIES)
                .expireAfterWrite(properties.getCacheTtl())
                .ticker(ticker)
                .build();
    }

    /** ZOTOC or META; ZOTOC when neither the database nor the properties know the site. */
    public AlertProvider provider(ProductType product, String site) {
        if (product != null) {
            AlertProvider provider = config(product.name(), site).provider();
            if (provider != null) {
                logSource("provider", product.name(), site, "database", provider);
                return provider;
            }
        }
        AlertProvider fallback = providerProperties.providerFor(product, site);
        logSource("provider", product == null ? null : product.name(), site, "properties", fallback);
        return fallback;
    }

    /**
     * Phones for an alert kind. As soon as a site has any contact in the database, the database decides alone,
     * even when nobody there receives this kind; the property list is used only for a site without contacts.
     */
    @Override
    public List<String> recipients(String product, String site, NotificationKind kind) {
        List<SiteRecipient> contacts = config(product, site).recipients();
        if (contacts != null) {
            List<String> phones = contacts.stream()
                    .filter(SiteRecipient::active)
                    .filter(kind == NotificationKind.REMINDER
                            ? SiteRecipient::receivesReminders : SiteRecipient::receivesAlerts)
                    .map(SiteRecipient::phone)
                    .toList();
            logSource("recipients", product, site, "database", contacts.size() + " contact(s)");
            return phones;
        }
        List<String> fallback = routingProperties.recipients(product, site, kind);
        logSource("recipients", product, site, "properties", fallback.size() + " number(s)");
        return fallback;
    }

    /** The site's own template, else the product's default, else the property; null when none is set. */
    @Override
    public Template template(String product, NotificationKind kind, String site) {
        Template template = config(product, site).templates().get(normalize(kind.name()));
        if (template != null) {
            logSource("template " + kind, product, site, "database", template.name());
            return template;
        }
        Template fallback = routingProperties.template(product, kind, site);
        logSource("template " + kind, product, site, "properties", fallback == null ? "none" : fallback.name());
        return fallback;
    }

    /** Forget everything cached: the next lookup reads the database (for the admin API, after its commit). */
    public void evictAll() {
        cache.invalidateAll();
        log.info("Site configuration cache cleared");
    }

    private SiteConfig config(String product, String site) {
        if (product == null || product.isBlank() || normalize(site).isEmpty()) {
            return SiteConfig.EMPTY;
        }
        return cache.get(new Key(product.trim().toUpperCase(Locale.ROOT), normalize(site)), k -> load(k, site));
    }

    private SiteConfig load(Key key, String site) {
        try {
            SiteConfig config = ownTransaction.execute(tx -> read(key, site));
            lastGood.put(key, config);
            return config;
        } catch (RuntimeException ex) {
            SiteConfig previous = lastGood.getIfPresent(key);
            log.error("Site configuration read failed | product={} | site={} | using {}",
                    key.product(), site, previous == null ? "application.properties" : "the last value read", ex);
            return previous == null ? SiteConfig.EMPTY : previous;
        }
    }

    private SiteConfig read(Key key, String site) {
        AlertSiteEntity row = findSite(key, site);
        Long siteId = row == null ? null : row.getId();

        Map<String, Template> byKind = new LinkedHashMap<>();
        for (WhatsAppTemplateEntity t : templates.findActive(key.product(), siteId)) {
            if (t.getTemplateName() == null || t.getTemplateName().isBlank()) {
                continue;
            }
            String language = t.getLanguage() == null || t.getLanguage().isBlank()
                    ? whatsAppProperties.getTemplateLanguage() : t.getLanguage().trim();
            Template template = new Template(t.getTemplateName().trim(), language);
            if (t.getSiteId() != null) {
                byKind.put(normalize(t.getKind()), template);
            } else {
                byKind.putIfAbsent(normalize(t.getKind()), template);
            }
        }
        if (row == null) {
            return new SiteConfig(null, null, Map.copyOf(byKind));
        }
        List<SiteRecipient> contacts = siteContacts.findRecipients(siteId);
        return new SiteConfig(parseProvider(row), contacts.isEmpty() ? null : List.copyOf(contacts), Map.copyOf(byKind));
    }

    /** The row with the same code; two rows that differ only in punctuation: the exact one, else the older. */
    private AlertSiteEntity findSite(Key key, String site) {
        List<AlertSiteEntity> matches = sites.findByProductCodeOrderById(key.product()).stream()
                .filter(s -> normalize(s.getSiteCode()).equals(key.site()))
                .toList();
        if (matches.size() < 2) {
            return matches.isEmpty() ? null : matches.get(0);
        }
        log.warn("{} alert_site rows match | product={} | site={}", matches.size(), key.product(), site);
        return matches.stream()
                .filter(s -> s.getSiteCode().trim().equalsIgnoreCase(site.trim()))
                .findFirst()
                .orElse(matches.get(0));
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

    /** One line per site and value, and again only when its source changes. */
    private void logSource(String what, String product, String site, String source, Object value) {
        String previous = loggedSource.asMap().put(product + "|" + normalize(site) + "|" + what, source);
        if (!source.equals(previous)) {
            log.info("Site configuration | product={} | site={} | {} from {}: {}", product, site, what, source, value);
        }
    }
}
