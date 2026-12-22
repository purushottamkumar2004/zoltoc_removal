package com.insightzz.alertService.config.site;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WhatsAppTemplateRepository extends JpaRepository<WhatsAppTemplateEntity, Long> {

    /** Every active template: product defaults (siteId null) and site overrides. */
    List<WhatsAppTemplateEntity> findByActiveTrueOrderById();
}
