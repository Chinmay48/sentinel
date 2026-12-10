package com.sentinel.core.dto;

import com.sentinel.core.model.enums.Severity;
import com.sentinel.core.model.enums.TelemetryLayer;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.Map;

public record TelemetryIngestRequest(
        @NotNull(message = "layer is required (APP_LOG, INFRA, SECURITY, TRANSACTION, NETWORK)")
        TelemetryLayer layer,

        @NotBlank(message = "eventType is required")
        String eventType,

        @NotNull(message = "severity is required")
        Severity severity,

        String sourceIp,

        String userIdentifier,

        Map<String, Object> payload,

        Instant occurredAt
) {}