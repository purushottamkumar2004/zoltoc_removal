package com.insightzz.alertService.whatsapp.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * One message the backend wants sent (CONTRACTS 6).
 *
 * @param kind      which message
 * @param product   "DPC" or "CONVEYOR" (the backend's ProductType name)
 * @param location  the product's site / project location, as used for the Zotoc bot lookup today
 * @param alertId   the alert this message is about
 * @param toPhone   null = the site's recipient list (whatsapp.recipients.&lt;product&gt;.&lt;location&gt;);
 *                  set = reply to the person who pressed a button (digits with country code)
 * @param variables the same keys the Zotoc bot gets today (CONTRACTS 5); values may be null
 */
public record Notification(
        NotificationKind kind,
        String product,
        String location,
        String alertId,
        String toPhone,
        Map<String, Object> variables) {

    public Notification {
        Objects.requireNonNull(kind, "kind");
        // Copy (null values allowed, unlike Map.copyOf) so later changes by the caller cannot leak in.
        variables = variables == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(variables));
    }

    /** Variable value, or null when missing. */
    public Object variable(String key) {
        return variables.get(key);
    }
}
