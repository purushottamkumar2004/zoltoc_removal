package com.insightzz.alertService.config.site;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AlertProductRepository extends JpaRepository<AlertProductEntity, String> {
}
