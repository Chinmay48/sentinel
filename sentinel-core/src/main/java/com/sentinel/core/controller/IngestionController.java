package com.sentinel.core.controller;

import com.sentinel.core.dto.TelemetryIngestRequest;
import com.sentinel.core.dto.TelemetryIngestResponse;
import com.sentinel.core.model.entity.MonitoredApp;
import com.sentinel.core.model.entity.TelemetryEvent;
import com.sentinel.core.repository.TelemetryEventRepository;
import com.sentinel.core.security.ApiKeyAuthFilter;
import com.sentinel.core.security.PiiRedactor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/ingest")
@RequiredArgsConstructor
public class IngestionController {

    private final TelemetryEventRepository telemetryEventRepository;
    private final PiiRedactor piiRedactor;

    @PostMapping
    public ResponseEntity<TelemetryIngestResponse> ingest(
            @Valid @RequestBody TelemetryIngestRequest request,
            HttpServletRequest httpRequest) {

        // 1. Retrieve the verified app attached earlier by ApiKeyAuthFilter
        MonitoredApp app = (MonitoredApp) httpRequest.getAttribute(ApiKeyAuthFilter.AUTHENTICATED_APP_ATTR);

        // 2. Scrub sensitive fields (passwords, JWTs, emails, account numbers) before saving
        Map<String, Object> cleanPayload = piiRedactor.redactMap(request.payload());
        String cleanUser = piiRedactor.redactText(request.userIdentifier());

        // 3. Persist the sanitized telemetry event into PostgreSQL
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

        // (In the next step, we will plug in the Redis Anomaly Engine right here!)
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(new TelemetryIngestResponse(saved.getId(), "INGESTED", false, null));
    }
}