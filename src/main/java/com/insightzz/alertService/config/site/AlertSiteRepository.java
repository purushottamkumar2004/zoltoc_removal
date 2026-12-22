package com.insightzz.alertService.config.site;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlertSiteRepository extends JpaRepository<AlertSiteEntity, Long> {

    List<AlertSiteEntity> findByProductCodeOrderById(String productCode);
}
