package com.insightzz.alertService.config.site;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AlertContactRepository extends JpaRepository<AlertContactEntity, Long> {
}
