package com.sentinel.core.service;

import com.sentinel.core.agent.IncidentInvestigationService;
import com.sentinel.core.model.entity.Incident;
import com.sentinel.core.model.entity.TelemetryEvent;
import com.sentinel.core.model.enums.IncidentStatus;
import com.sentinel.core.model.enums.Severity;
import com.sentinel.core.model.enums.TelemetryLayer;
import com.sentinel.core.repository.IncidentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AnomalyDetectionService {

    private final StringRedisTemplate redisTemplate;
    private final IncidentRepository incidentRepository;
    private final IncidentInvestigationService incidentInvestigationService;

    private static final List<IncidentStatus> ACTIVE_STATUSES = List.of(
            IncidentStatus.OPEN,
            IncidentStatus.INVESTIGATING,
            IncidentStatus.AWAITING_APPROVAL
    );

    public Optional<Incident> evaluate(TelemetryEvent event) {
        Long appId = event.getApp().getId();
        String eventType = event.getEventType().toUpperCase();

        // Rule 1: Brute-Force Login (> 10 failed logins from same IP in 60 seconds)
        if (event.getLayer() == TelemetryLayer.SECURITY && "LOGIN_FAILED".equals(eventType) && event.getSourceIp() != null) {
            String key = "sentinel:rate:login_fail:" + appId + ":" + event.getSourceIp();
            long count = incrementWithWindow(key, Duration.ofSeconds(60));
            if (count > 10) {
                return openOrReuseIncident(event, "BRUTE_FORCE_LOGIN", Severity.HIGH, event.getSourceIp(),
                        "Detected " + count + " failed logins in 60s from IP " + event.getSourceIp());
            }
        }

        // Rule 2: Rapid Transfer Velocity (>= 3 transfers by same user in 10 seconds)
        if (event.getLayer() == TelemetryLayer.TRANSACTION && "TRANSFER_COMPLETED".equals(eventType) && event.getUserIdentifier() != null) {
            String key = "sentinel:rate:tx:" + appId + ":" + event.getUserIdentifier();
            long count = incrementWithWindow(key, Duration.ofSeconds(10));
            if (count >= 3) {
                return openOrReuseIncident(event, "RAPID_TRANSFER_VELOCITY", Severity.CRITICAL, event.getUserIdentifier(),
                        "Detected " + count + " transfers within 10s for user " + event.getUserIdentifier());
            }
        }

        // Rule 3: Wallet Ledger Mismatch (Immediate Critical Alert)
        if (event.getLayer() == TelemetryLayer.TRANSACTION && "LEDGER_MISMATCH".equals(eventType)) {
            String target = event.getUserIdentifier() != null ? event.getUserIdentifier() : "wallet-ledger";
            return openOrReuseIncident(event, "LEDGER_BALANCE_MISMATCH", Severity.CRITICAL, target,
                    "Wallet balance does not match SUM(ledger_entries)");
        }

        // Rule 4: Database Connection Pool Exhaustion (> 90% active HikariCP connections)
        if (event.getLayer() == TelemetryLayer.INFRA && event.getPayloadJson() != null) {
            Object poolUsage = event.getPayloadJson().get("dbPoolUsagePercent");
            if (poolUsage instanceof Number num && num.doubleValue() > 90.0) {
                return openOrReuseIncident(event, "DB_POOL_EXHAUSTION", Severity.HIGH, "hikari-db-pool",
                        "Database connection pool usage reached " + num.doubleValue() + "%");
            }
        }

        // Rule 5: Impossible Travel / VPN Login Anomaly (Needs AI + User Context check!)
        if (event.getLayer() == TelemetryLayer.SECURITY && "IMPOSSIBLE_TRAVEL".equals(eventType) && event.getUserIdentifier() != null) {
            return openOrReuseIncident(event, "IMPOSSIBLE_TRAVEL_LOGIN", Severity.MEDIUM, event.getUserIdentifier(),
                    "Login location changed rapidly for user " + event.getUserIdentifier());
        }

        return Optional.empty();
    }

    private long incrementWithWindow(String key, Duration window) {
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, window);
        }
        return count != null ? count : 0L;
    }

    private Optional<Incident> openOrReuseIncident(
            TelemetryEvent event,
            String triggerRule,
            Severity severity,
            String targetIdentifier,
            String reason) {

        Long appId = event.getApp().getId();

        Optional<Incident> existing = incidentRepository
                .findFirstByAppIdAndTriggerRuleAndTargetIdentifierAndStatusIn(
                        appId, triggerRule, targetIdentifier, ACTIVE_STATUSES);

        if (existing.isPresent()) {
            return existing;
        }

        Map<String, Object> initialAudit = new LinkedHashMap<>();
        initialAudit.put("timestamp", Instant.now().toString());
        initialAudit.put("actor", "REDIS_RULE_ENGINE");
        initialAudit.put("action", "INCIDENT_OPENED");
        initialAudit.put("details", reason);

        Incident newIncident = Incident.builder()
                .app(event.getApp())
                .triggerRule(triggerRule)
                .severity(severity)
                .status(IncidentStatus.OPEN)
                .targetIdentifier(targetIdentifier)
                .auditTrailJson(new ArrayList<>(List.of(initialAudit)))
                .build();

        Incident saved = incidentRepository.save(newIncident);

        // Hand off to local Ollama (qwen3:4b) in the background
        incidentInvestigationService.investigateAsync(saved.getId());

        return Optional.of(saved);
    }
}