package com.sentinel.core.mcp;

import com.sentinel.core.model.entity.TelemetryEvent;
import com.sentinel.core.model.enums.TelemetryLayer;
import com.sentinel.core.repository.TelemetryEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class SentinelInvestigationTools {

    private final TelemetryEventRepository telemetryEventRepository;

    @Tool(description = "Fetch up to 50 recent telemetry events across all layers for a specific source IP address within the last 15 minutes.")
    public List<Map<String, Object>> fetchEventsByIp(
            @ToolParam(description = "The ID of the monitored application") Long appId,
            @ToolParam(description = "The source IP address to investigate") String sourceIp) {

        Instant fifteenMinutesAgo = Instant.now().minus(15, ChronoUnit.MINUTES);
        List<TelemetryEvent> events = telemetryEventRepository
                .findTop50ByAppIdAndSourceIpAndOccurredAtAfterOrderByOccurredAtDesc(
                        appId, sourceIp, fifteenMinutesAgo);

        return events.stream().map(this::toCompactMap).toList();
    }

    @Tool(description = "Inspect recent activity, transfers, and security events for a specific user identifier within the last 15 minutes.")
    public List<Map<String, Object>> checkTransactionVelocity(
            @ToolParam(description = "The ID of the monitored application") Long appId,
            @ToolParam(description = "The user identifier (e.g., user_42) to investigate") String userIdentifier) {

        Instant fifteenMinutesAgo = Instant.now().minus(15, ChronoUnit.MINUTES);
        List<TelemetryEvent> events = telemetryEventRepository
                .findTop50ByAppIdAndUserIdentifierAndOccurredAtAfterOrderByOccurredAtDesc(
                        appId, userIdentifier, fifteenMinutesAgo);

        return events.stream().map(this::toCompactMap).toList();
    }

    @Tool(description = "Inspect the latest 20 infrastructure health snapshots (CPU load, JVM heap memory, HikariCP database connection pool usage).")
    public List<Map<String, Object>> inspectInfraMetrics(
            @ToolParam(description = "The ID of the monitored application") Long appId) {

        List<TelemetryEvent> infraEvents = telemetryEventRepository
                .findTop20ByAppIdAndLayerOrderByOccurredAtDesc(appId, TelemetryLayer.INFRA);

        return infraEvents.stream().map(this::toCompactMap).toList();
    }

    @Tool(description = "Check whether a user has approved VPN usage, known travel status, or recent user context metadata to rule out false alarms.")
    public Map<String, Object> checkUserContext(
            @ToolParam(description = "The ID of the monitored application") Long appId,
            @ToolParam(description = "The user identifier to check context for") String userIdentifier) {

        Instant oneDayAgo = Instant.now().minus(24, ChronoUnit.HOURS);
        List<TelemetryEvent> recentUserEvents = telemetryEventRepository
                .findTop50ByAppIdAndUserIdentifierAndOccurredAtAfterOrderByOccurredAtDesc(
                        appId, userIdentifier, oneDayAgo);

        boolean approvedVpn = false;
        boolean knownTravel = false;

        for (TelemetryEvent event : recentUserEvents) {
            Map<String, Object> payload = event.getPayloadJson();
            if (payload != null) {
                if (Boolean.TRUE.equals(payload.get("approvedVpn"))) {
                    approvedVpn = true;
                }
                if (Boolean.TRUE.equals(payload.get("knownTravel"))) {
                    knownTravel = true;
                }
            }
        }

        Map<String, Object> context = new LinkedHashMap<>();
        context.put("userIdentifier", userIdentifier);
        context.put("approvedVpn", approvedVpn);
        context.put("knownTravel", knownTravel);
        context.put("recentEventCount24h", recentUserEvents.size());
        return context;
    }

    private Map<String, Object> toCompactMap(TelemetryEvent event) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", event.getId());
        map.put("layer", event.getLayer().name());
        map.put("eventType", event.getEventType());
        map.put("severity", event.getSeverity().name());
        map.put("sourceIp", event.getSourceIp());
        map.put("userIdentifier", event.getUserIdentifier());
        map.put("payload", event.getPayloadJson());
        map.put("occurredAt", event.getOccurredAt().toString());
        return map;
    }
}