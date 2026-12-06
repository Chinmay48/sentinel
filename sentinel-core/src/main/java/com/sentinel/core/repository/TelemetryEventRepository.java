package com.sentinel.core.repository;

import com.sentinel.core.model.entity.TelemetryEvent;
import com.sentinel.core.model.enums.TelemetryLayer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface TelemetryEventRepository extends JpaRepository<TelemetryEvent, Long> {

    List<TelemetryEvent> findTop50ByAppIdAndSourceIpAndOccurredAtAfterOrderByOccurredAtDesc(
            Long appId, String sourceIp, Instant after);

    List<TelemetryEvent> findTop50ByAppIdAndUserIdentifierAndOccurredAtAfterOrderByOccurredAtDesc(
            Long appId, String userIdentifier, Instant after);

    List<TelemetryEvent> findTop20ByAppIdAndLayerOrderByOccurredAtDesc(
            Long appId, TelemetryLayer layer);
}