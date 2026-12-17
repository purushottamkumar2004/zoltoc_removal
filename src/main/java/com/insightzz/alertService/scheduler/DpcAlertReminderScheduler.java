
package com.insightzz.alertService.scheduler;

import com.insightzz.alertService.entity.BotConfigurationEntity;
import com.insightzz.alertService.entity.DpcAlertEntity;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.processor.Impl.DpcAlertProcessor;
import com.insightzz.alertService.repository.BotConfigurationRepository;
import com.insightzz.alertService.repository.DpcAlertRepository;
import com.insightzz.alertService.service.notify.AlertSender;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class DpcAlertReminderScheduler {

    private final DpcAlertRepository dpcAlertRepository;
    private final BotConfigurationRepository botConfigurationRepository;
    private final DpcAlertProcessor dpcAlertProcessor;
    private final AlertSender alertSender;

    @Scheduled(fixedDelay = 60000)
    public void resendPendingDpcAlerts() {

        LocalDateTime now = LocalDateTime.now();
        List<DpcAlertEntity> alerts =
                dpcAlertRepository.findAlertsDueForReminder(
                        now.minusHours(4),
                        now.minusHours(4)
                );

        for (DpcAlertEntity entity : alerts) {
            try {
                // Recheck the current status before sending.
                DpcAlertEntity current =
                        dpcAlertRepository.findByAlertId(entity.getAlertId())
                                .orElse(null);

                if (current == null ||
                        !"DETECTED".equalsIgnoreCase(current.getStatus())) {
                    continue;
                }

                // ZOTOC only; a META site needs no bot_configuration row (F18).
                BotConfigurationEntity bot = alertSender.usesMeta(ProductType.DPC, current.getPlant())
                        ? null
                        : botConfigurationRepository
                                .findByProductAndProjectLocationAndActiveTrue(
                                        ProductType.DPC,
                                        current.getPlant()
                                )
                                .orElseThrow(() ->
                                        new IllegalStateException(
                                                "DPC bot configuration missing for plant: "
                                                        + current.getPlant()));

                // Send the same alert again, using the same alert ID.
                dpcAlertProcessor.sendReminderNotification(current, bot);

                current.setLastReminderSentAt(LocalDateTime.now());
                dpcAlertRepository.save(current);

                log.info(
                        "DPC reminder sent. alertId={}, plant={}",
                        current.getAlertId(),
                        current.getPlant()
                );

            } catch (Exception ex) {
                log.error(
                        "Failed to send DPC reminder. alertId={}",
                        entity.getAlertId(),
                        ex
                );
            }
        }
    }


}
