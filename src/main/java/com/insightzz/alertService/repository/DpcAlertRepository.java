package com.insightzz.alertService.repository;

import com.insightzz.alertService.entity.ConveyorAlertEntity;
import com.insightzz.alertService.entity.DpcAlertEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DpcAlertRepository extends JpaRepository<DpcAlertEntity, Long> {
    Optional<DpcAlertEntity> findByAlertId(
            String alertId
    );

    Optional<DpcAlertEntity>
    findFirstByPlantAndIsAlertSyncOrderByActionTimeAsc(
            String plant,
            Integer isAlertSync
    );
}
