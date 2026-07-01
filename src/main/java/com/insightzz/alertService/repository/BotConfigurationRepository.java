package com.insightzz.alertService.repository;

import com.insightzz.alertService.entity.BotConfigurationEntity;
import com.insightzz.alertService.enums.ProductType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;


public interface BotConfigurationRepository
        extends JpaRepository<BotConfigurationEntity, Long> {

    Optional<BotConfigurationEntity>
    findByProductAndProjectLocationAndActiveTrue(

            ProductType product,

            String projectLocation

    );

}
