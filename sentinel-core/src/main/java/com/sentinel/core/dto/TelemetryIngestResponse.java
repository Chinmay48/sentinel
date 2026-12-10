package com.sentinel.core.dto;

public record TelemetryIngestResponse(
        Long eventId,
        String status,
        boolean anomalyTriggered,
        Long incidentId
) {}