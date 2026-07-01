package com.insightzz.alertService.repository;

import com.insightzz.alertService.entity.ConveyorAlertEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ConveyorAlertRepository
        extends JpaRepository<ConveyorAlertEntity, Long> {

    Optional<ConveyorAlertEntity> findByAlertId(
            String alertId
    );

    Optional<ConveyorAlertEntity> findTopByAssetIdAndStatusInOrderByCreatedAtDesc(
            String assetId,
            java.util.List<String> status

    );
    Optional<ConveyorAlertEntity>
    findFirstByPlantAndIsAlertSyncOrderByActionTimeAsc(
            String plant,
            Integer isAlertSync
    );

    Optional<ConveyorAlertEntity>
    findFirstByIsAlertSyncOrderByActionTimeAsc(
            Integer isAlertSync
    );
}
