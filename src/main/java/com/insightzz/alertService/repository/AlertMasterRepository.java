package com.insightzz.alertService.repository;

import com.insightzz.alertService.entity.AlertMasterEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AlertMasterRepository extends JpaRepository<AlertMasterEntity, Long> {

    Optional<AlertMasterEntity> findByAlertId(String alertId);
}
