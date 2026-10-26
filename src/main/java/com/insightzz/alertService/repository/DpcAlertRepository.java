package com.insightzz.alertService.repository;

import com.insightzz.alertService.entity.ConveyorAlertEntity;
import com.insightzz.alertService.entity.DpcAlertEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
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
    @Query("""
    SELECT d
    FROM DpcAlertEntity d
    WHERE d.status = 'DETECTED'
      AND d.createdAt <= :createdCutoff
      AND (
          d.lastReminderSentAt IS NULL
          OR d.lastReminderSentAt <= :reminderCutoff
      )
""")
    List<DpcAlertEntity> findAlertsDueForReminder(
            @Param("createdCutoff") LocalDateTime createdCutoff,
            @Param("reminderCutoff") LocalDateTime reminderCutoff
    );
}
