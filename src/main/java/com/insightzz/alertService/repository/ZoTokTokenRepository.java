package com.insightzz.alertService.repository;


import com.insightzz.alertService.entity.ZoTokTokenEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ZoTokTokenRepository
        extends JpaRepository<ZoTokTokenEntity,Long> {

    Optional<ZoTokTokenEntity>
    findTopByOrderByIdDesc();



}
