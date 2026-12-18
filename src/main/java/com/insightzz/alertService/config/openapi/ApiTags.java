package com.insightzz.alertService.config.openapi;

/** Swagger tag names (F22). The webhook controller in whatsapp/ repeats {@link #META} as a literal. */
public final class ApiTags {

    public static final String CREATE = "Alert creation (main server)";
    public static final String PLANT = "Plant (poll + ACK)";
    public static final String BUTTON = "Button actions";
    public static final String ZOTOC = "Zotoc bot queries";
    public static final String META = "Meta WhatsApp webhook";

    private ApiTags() {
    }
}
