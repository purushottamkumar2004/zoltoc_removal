package com.insightzz.alertService.whatsapp.webhook;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The last N WhatsApp message ids seen by the webhook, in memory (CONTRACTS 8: drop a message id
 * already seen). Meta can deliver the same event more than once; the backend also ignores a second
 * action on the same alert, so losing this set on restart is harmless.
 */
final class SeenMessageIds {

    private final Map<String, Boolean> ids;

    SeenMessageIds(int capacity) {
        this.ids = new LinkedHashMap<>(Math.min(capacity, 1024), 0.75f, false) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > capacity;
            }
        };
    }

    /** True the first time an id is offered, false for every later time (while it is remembered). */
    synchronized boolean firstTime(String id) {
        return ids.putIfAbsent(id, Boolean.TRUE) == null;
    }

    synchronized int size() {
        return ids.size();
    }
}
