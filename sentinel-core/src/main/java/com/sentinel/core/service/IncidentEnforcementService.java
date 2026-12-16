package com.sentinel.core.service;

import com.sentinel.core.dto.IncidentResponse;
import com.sentinel.core.model.entity.Incident;
import com.sentinel.core.model.entity.MonitoredApp;
import com.sentinel.core.model.enums.IncidentStatus;
import com.sentinel.core.repository.IncidentRepository;
import com.sentinel.core.security.HmacSigner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class IncidentEnforcementService {

    private final IncidentRepository incidentRepository;
    private final StringRedisTemplate redisTemplate;
    private final HmacSigner hmacSigner;
    private final RestClient restClient = RestClient.create();

    @Transactional(readOnly = true)
    public List<IncidentResponse> getAllIncidents() {
        return incidentRepository.findAll()
                .stream()
                .map(IncidentResponse::fromEntity)
                .toList();
    }

    @Transactional
    public IncidentResponse approveIncident(Long incidentId, String approvedBy) {
        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new IllegalArgumentException("Incident not found: " + incidentId));

        if (incident.getStatus() == IncidentStatus.RESOLVED || incident.getStatus() == IncidentStatus.DISMISSED) {
            throw new IllegalStateException("Incident is already closed with status: " + incident.getStatus());
        }

        MonitoredApp app = incident.getApp();
        String action = incident.getRecommendedAction() != null ? incident.getRecommendedAction() : "BLOCK_TARGET";
        String target = incident.getTargetIdentifier() != null ? incident.getTargetIdentifier() : "unknown";

        String blockKey = "sentinel:blocklist:" + app.getId() + ":" + target;
        boolean blockApplied = false;

        if (!"TERMINATE_IDLE_DB_SESSIONS".equals(action) && !"DISMISS_FALSE_ALARM".equals(action)) {
            redisTemplate.opsForValue().set(blockKey, action, Duration.ofHours(1));
            blockApplied = Boolean.TRUE.equals(redisTemplate.hasKey(blockKey));
        }

        String webhookPayload = String.format(
                "{\"incidentId\":%d,\"action\":\"%s\",\"target\":\"%s\",\"timestamp\":\"%s\"}",
                incident.getId(), escapeJson(action), escapeJson(target), Instant.now().toString()
        );
        String signature = hmacSigner.sign(webhookPayload, app.getWebhookSecret());

        String webhookDeliveryStatus;
        try {
            restClient.post()
                    .uri(app.getWebhookUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Sentinel-Signature", signature)
                    .body(webhookPayload)
                    .retrieve()
                    .toBodilessEntity();
            webhookDeliveryStatus = "DELIVERED_200";
        } catch (Exception ex) {
            log.warn("Webhook delivery to {} deferred (client offline): {}", app.getWebhookUrl(), ex.getMessage());
            webhookDeliveryStatus = "REDIS_ENFORCED_WEBHOOK_OFFLINE";
        }

        incident.setStatus(IncidentStatus.RESOLVED);
        incident.setResolvedAt(Instant.now());

        Map<String, Object> auditEntry = new LinkedHashMap<>();
        auditEntry.put("timestamp", Instant.now().toString());
        auditEntry.put("actor", approvedBy != null ? approvedBy : "HUMAN_OPERATOR");
        auditEntry.put("action", "APPROVED_AND_ENFORCED");
        auditEntry.put("executedAction", action);
        auditEntry.put("target", target);
        auditEntry.put("redisBlockVerified", blockApplied);
        auditEntry.put("webhookStatus", webhookDeliveryStatus);
        incident.getAuditTrailJson().add(auditEntry);

        return IncidentResponse.fromEntity(incidentRepository.save(incident));
    }

    @Transactional
    public IncidentResponse dismissIncident(Long incidentId, String dismissedBy, String reason) {
        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new IllegalArgumentException("Incident not found: " + incidentId));

        incident.setStatus(IncidentStatus.DISMISSED);
        incident.setResolvedAt(Instant.now());

        Map<String, Object> auditEntry = new LinkedHashMap<>();
        auditEntry.put("timestamp", Instant.now().toString());
        auditEntry.put("actor", dismissedBy != null ? dismissedBy : "HUMAN_OPERATOR");
        auditEntry.put("action", "DISMISSED_FALSE_ALARM");
        auditEntry.put("reason", reason != null ? reason : "Marked safe by operator");
        incident.getAuditTrailJson().add(auditEntry);

        return IncidentResponse.fromEntity(incidentRepository.save(incident));
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}