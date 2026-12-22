package com.insightzz.alertService.config.site;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AlertSiteContactRepository extends JpaRepository<AlertSiteContactEntity, Long> {

    /** One contact of a site; active = the person and the link are both active. */
    record SiteRecipient(String phone, boolean active, boolean receivesAlerts, boolean receivesReminders) {
    }

    /** Every contact linked to the site, inactive ones too, in the order they were added. */
    @Query("""
            select new com.insightzz.alertService.config.site.AlertSiteContactRepository$SiteRecipient(
                c.phoneE164,
                case when c.active = true and sc.active = true then true else false end,
                sc.receivesAlerts, sc.receivesReminders)
            from AlertSiteContactEntity sc join AlertContactEntity c on c.id = sc.contactId
            where sc.siteId = :siteId
            order by sc.id
            """)
    List<SiteRecipient> findRecipients(@Param("siteId") Long siteId);
}
