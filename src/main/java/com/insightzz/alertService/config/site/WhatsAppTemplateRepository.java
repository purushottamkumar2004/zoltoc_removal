package com.insightzz.alertService.config.site;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface WhatsAppTemplateRepository extends JpaRepository<WhatsAppTemplateEntity, Long> {

    /** Active product defaults, plus the active overrides of one site (siteId null = defaults only). */
    @Query("""
            select t from WhatsAppTemplateEntity t
            where t.productCode = :productCode and t.active = true
              and (t.siteId is null or t.siteId = :siteId)
            order by t.id
            """)
    List<WhatsAppTemplateEntity> findActive(@Param("productCode") String productCode, @Param("siteId") Long siteId);
}
