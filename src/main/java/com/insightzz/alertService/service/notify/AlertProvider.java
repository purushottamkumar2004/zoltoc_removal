package com.insightzz.alertService.service.notify;

/** Who delivers the WhatsApp messages of one product + location (D-007, CONTRACTS 10). */
public enum AlertProvider {
    /** Zotoc bot API through ZoTokClient: today's behaviour and the default. */
    ZOTOC,
    /** Meta WhatsApp Cloud API through the whatsapp module's AlertNotifier. */
    META
}
