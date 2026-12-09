package com.insightzz.alertService.service.notify;

import com.insightzz.alertService.enums.ProductType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * {@code alerts.provider.<product>.<location> = ZOTOC | META} (D-007, CONTRACTS 10).
 * <p>
 * Location is the string the code uses for the bot_configuration lookup today (e.g. {@code UTCL-Baga}).
 * Product and location match ignoring case and punctuation, like {@code whatsapp.recipients.*}:
 * {@code alerts.provider.dpc.utcl-baga=META} and {@code alerts.provider.DPC.UTCL-Baga=META} are the same key.
 * A missing key, an empty value or an unknown value means ZOTOC (an unknown value is logged).
 */
@Slf4j
@Component
@ConfigurationProperties(prefix = "alerts")
public class AlertProviderProperties {

    private Map<String, Map<String, String>> provider = new LinkedHashMap<>();

    public AlertProvider providerFor(ProductType product, String location) {
        if (product == null) {
            return AlertProvider.ZOTOC;
        }
        String value = lookup(lookup(provider, product.name()), location);
        if (value == null || value.isBlank()) {
            return AlertProvider.ZOTOC;
        }
        try {
            return AlertProvider.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            log.warn("alerts.provider.{}.{} has unknown value '{}': using ZOTOC", product, location, value);
            return AlertProvider.ZOTOC;
        }
    }

    static String normalize(String key) {
        return key == null ? "" : key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static <V> V lookup(Map<String, V> map, String key) {
        if (map == null || key == null) {
            return null;
        }
        String wanted = normalize(key);
        for (Map.Entry<String, V> e : map.entrySet()) {
            if (normalize(e.getKey()).equals(wanted)) {
                return e.getValue();
            }
        }
        return null;
    }

    public Map<String, Map<String, String>> getProvider() {
        return provider;
    }

    public void setProvider(Map<String, Map<String, String>> provider) {
        this.provider = provider == null ? new LinkedHashMap<>() : provider;
    }
}
