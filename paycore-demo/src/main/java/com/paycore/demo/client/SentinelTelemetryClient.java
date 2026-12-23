package com.paycore.demo.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
@Slf4j
public class SentinelTelemetryClient {
    private final RestClient restClient=RestClient.create();

    @Value("${sentinel.ingest-url}")
    private String ingestUrl;
    @Value("${sentinel.api-key}")
    private String apiKey;

    @Async
    public void sendEvent(String layer, String eventType, String severity, String sourceIp, String userIdentifier, Map<String,Object> payload){

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("layer", layer);
        body.put("eventType", eventType);
        body.put("severity", severity);
        body.put("sourceIp", sourceIp);
        body.put("userIdentifier", userIdentifier);
        body.put("payload", payload != null ? payload : Map.of());
        body.put("occurredAt", Instant.now().toString());
        try{
            restClient.post()
                    .uri(ingestUrl)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-API-key",apiKey)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Could not ship telemetry ({}/{}) to Sentinel: {}", layer, eventType, ex.getMessage());
        }
    }

}
