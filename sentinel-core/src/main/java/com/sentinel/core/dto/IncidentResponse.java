package com.sentinel.core.dto;

import com.sentinel.core.model.entity.Incident;
import com.sentinel.core.model.enums.IncidentStatus;
import com.sentinel.core.model.enums.Severity;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record IncidentResponse(
        Long id,
        Long appId,
        String appName,
        String triggerRule,
        Severity severity,
        Double confidenceScore,
        IncidentStatus status,
        Map<String, Object> aiSummary,
        String recommendedAction,
        String targetIdentifier,
        List<Map<String,Object>> auditTrail,
        Instant createdAt,
        Instant resolvedAt
) {
    public static IncidentResponse fromEntity(Incident incident) {
        return new IncidentResponse(
                incident.getId(),
                incident.getApp().getId(),
                incident.getApp().getAppName(),
                incident.getTriggerRule(),
                incident.getSeverity(),
                incident.getConfidenceScore(),
                incident.getStatus(),
                incident.getAiSummaryJson(),
                incident.getRecommendedAction(),
                incident.getTargetIdentifier(),
                incident.getAuditTrailJson(),
                incident.getCreatedAt(),
                incident.getResolvedAt()
        );
    }
}