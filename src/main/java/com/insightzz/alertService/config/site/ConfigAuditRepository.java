package com.insightzz.alertService.config.site;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ConfigAuditRepository extends JpaRepository<ConfigAuditEntity, Long> {
}
