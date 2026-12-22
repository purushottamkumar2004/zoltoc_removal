package com.insightzz.alertService.whatsapp.api;

import java.util.List;

/**
 * Who gets an alert and with which template (F19a). The backend implements it from the database
 * (SiteConfigService); without that bean the module uses its own whatsapp.* properties.
 */
public interface AlertRouting {

    /** An approved template: its name and the language code it was approved in. */
    record Template(String name, String language) {
    }

    /** Phones that get this kind of alert for a product + site; empty when none. */
    List<String> recipients(String product, String site, NotificationKind kind);

    /** Template for a product + kind (+ site override), or null when none is configured. */
    Template template(String product, NotificationKind kind, String site);
}
