package com.insightzz.alertService.whatsapp.config;

import com.insightzz.alertService.whatsapp.api.AlertRouting;
import com.insightzz.alertService.whatsapp.api.NotificationKind;

import java.util.List;

/** {@link AlertRouting} from whatsapp.recipients.*, whatsapp.templates.* and whatsapp.template-language only. */
public class PropertiesAlertRouting implements AlertRouting {

    private final WhatsAppProperties properties;

    public PropertiesAlertRouting(WhatsAppProperties properties) {
        this.properties = properties;
    }

    @Override
    public List<String> recipients(String product, String site, NotificationKind kind) {
        return properties.recipientsFor(product, site);
    }

    @Override
    public Template template(String product, NotificationKind kind, String site) {
        String name = properties.templateFor(product, kind.name());
        return name == null || name.isBlank() ? null : new Template(name, properties.getTemplateLanguage());
    }
}
