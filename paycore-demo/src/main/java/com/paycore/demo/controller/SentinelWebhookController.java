package com.paycore.demo.controller;

import com.paycore.demo.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/sentinel")
@RequiredArgsConstructor
public class SentinelWebhookController {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private final WalletRepository walletRepository;
    private final ObjectMapper objectMapper;

    @Value("${sentinel.webhook-secret}")
    private String webhookSecret;

    @PostMapping("/enforce")
    public ResponseEntity<Map<String,Object>> enforce(
            @RequestHeader(value = "X-Sentinel-Signature", required = false) String signature,
            @RequestBody String rawBody) {

        if (signature == null || signature.isBlank()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Missing X-Sentinel-Signature header"));
        }

        String expected = computeHmacHex(rawBody, webhookSecret);
        boolean valid = MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.trim().getBytes(StandardCharsets.UTF_8));

        if (!valid) {
            log.warn("Rejected spoofed webhook signature on /sentinel/enforce");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid HMAC signature"));
        }

        try {
            JsonNode node = objectMapper.readTree(rawBody);
            long incidentId = node.path("incidentId").asLong();
            String action = node.path("action").asText();
            String target = node.path("target").asText();

            log.info(">>> [Sentinel Webhook] Verified Incident #{} -> Action: {}, Target: {}",
                    incidentId, action, target);

            if ("FREEZE_WALLET".equalsIgnoreCase(action)) {
                walletRepository.findByUserIdentifier(target).ifPresent(wallet -> {
                    wallet.setFrozen(true);
                    walletRepository.save(wallet);
                    log.info(">>> [PayCore] Froze wallet for user {}", target);
                });
            }

            return ResponseEntity.ok(Map.of(
                    "status", "ENFORCED",
                    "incidentId", incidentId,
                    "action", action,
                    "target", target
            ));
        } catch (Exception ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Invalid webhook JSON: " + ex.getMessage()));
        }
    }

    private String computeHmacHex(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to verify HMAC-SHA256 signature", e);
        }
    }
}