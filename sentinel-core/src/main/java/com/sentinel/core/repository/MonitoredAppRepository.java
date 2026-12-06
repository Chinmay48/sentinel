package com.sentinel.core.repository;

import com.sentinel.core.model.entity.MonitoredApp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MonitoredAppRepository extends JpaRepository<MonitoredApp, Long> {

    Optional<MonitoredApp> findByApiKeyHashAndActiveTrue(String apiKeyHash);
}