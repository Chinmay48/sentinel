package com.sentinel.core.controller;

import com.sentinel.core.dto.TelemetryIngestRequest;
import com.sentinel.core.dto.TelemetryIngestResponse;
import com.sentinel.core.model.entity.Incident;
import com.sentinel.core.model.entity.MonitoredApp;
import com.sentinel.core.model.entity.TelemetryEvent;
import com.sentinel.core.repository.TelemetryEventRepository;
import com.sentinel.core.security.ApiKeyAuthFilter;
import com.sentinel.core.security.PiiRedactor;
import com.sentinel.core.service.AnomalyDetectionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/ingest")
@RequiredArgsConstructor
public class IngestionController {

    private final TelemetryEventRepository telemetryEventRepository;
    private final PiiRedactor piiRedactor;
    private final AnomalyDetectionService anomalyDetectionService;

    @PostMapping
    public ResponseEntity<TelemetryIngestResponse> ingest(
            @Valid @RequestBody TelemetryIngestRequest request,
            HttpServletRequest httpRequest) {

        MonitoredApp app = (MonitoredApp) httpRequest.getAttribute(ApiKeyAuthFilter.AUTHENTICATED_APP_ATTR);

        Map<String, Object> cleanPayload = piiRedactor.redactMap(request.payload());
        String cleanUser = piiRedactor.redactText(request.userIdentifier());

        TelemetryEvent event = TelemetryEvent.builder()
                .app(app)
                .layer(request.layer())
                .eventType(request.eventType())
                .severity(request.severity())
                .sourceIp(request.sourceIp())
                .userIdentifier(cleanUser)
                .payloadJson(cleanPayload)
                .occurredAt(request.occurredAt() != null ? request.occurredAt() : Instant.now())
                .build();

        TelemetryEvent saved = telemetryEventRepository.save(event);

        // Evaluate deterministic Redis rules in < 2 ms
        Optional<Incident> triggeredIncident = anomalyDetectionService.evaluate(saved);

        boolean triggered = triggeredIncident.isPresent();
        Long incidentId = triggeredIncident.map(Incident::getId).orElse(null);

        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(new TelemetryIngestResponse(saved.getId(), "INGESTED", triggered, incidentId));
    }
}