package com.paycore.demo.controller;

import com.paycore.demo.client.SentinelTelemetryClient;
import com.paycore.demo.model.LedgerEntry;
import com.paycore.demo.model.Wallet;
import com.paycore.demo.repository.LedgerEntryRepository;
import com.paycore.demo.repository.WalletRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PayCoreController {

    private final WalletRepository walletRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final SentinelTelemetryClient telemetryClient;

    @PostMapping("/auth/login")
    public ResponseEntity<Map<String, String>> login(
            @RequestBody Map<String, String> body,
            HttpServletRequest request) {

        String userId = body.getOrDefault("userIdentifier", "unknown");
        String password = body.getOrDefault("password", "");
        String clientIp = extractClientIp(request);

        boolean success = "paycore123".equals(password);

        if (!success) {
            telemetryClient.sendEvent(
                    "SECURITY",
                    "LOGIN_FAILED",
                    "MEDIUM",
                    clientIp,
                    userId,
                    Map.of("reason", "INVALID_CREDENTIALS")
            );
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("status", "FAILED", "message", "Invalid credentials"));
        }

        telemetryClient.sendEvent(
                "SECURITY",
                "LOGIN_SUCCESS",
                "LOW",
                clientIp,
                userId,
                Map.of("channel", "web")
        );
        return ResponseEntity.ok(Map.of("status", "AUTHENTICATED", "userIdentifier", userId));
    }

    @PostMapping("/wallets/transfer")
    @Transactional
    public ResponseEntity<Map<String, Serializable>> transfer(
            @RequestBody Map<String, Object> body,
            HttpServletRequest request) {

        String userId = String.valueOf(body.getOrDefault("userIdentifier", "user_42"));
        BigDecimal amount = new BigDecimal(String.valueOf(body.getOrDefault("amount", "100.00")));
        String clientIp = extractClientIp(request);

        Wallet wallet = walletRepository.findByUserIdentifier(userId)
                .orElseThrow(() -> new IllegalArgumentException("Wallet not found: " + userId));

        if (wallet.isFrozen()) {
            return ResponseEntity.status(HttpStatus.LOCKED)
                    .body(Map.of("error", "Wallet is frozen by Sentinel security policy", "userIdentifier", userId));
        }

        if (wallet.getBalance().compareTo(amount) < 0) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Insufficient balance"));
        }

        wallet.setBalance(wallet.getBalance().subtract(amount));
        walletRepository.save(wallet);

        String refId = "TX-" + UUID.randomUUID().toString().substring(0, 8);
        ledgerEntryRepository.save(LedgerEntry.builder()
                .userIdentifier(userId)
                .entryType("DEBIT")
                .amount(amount)
                .referenceId(refId)
                .build());

        telemetryClient.sendEvent(
                "TRANSACTION",
                "TRANSFER_COMPLETED",
                "LOW",
                clientIp,
                userId,
                Map.of("amount", amount, "referenceId", refId, "newBalance", wallet.getBalance())
        );

        return ResponseEntity.ok(Map.of(
                "status", "COMPLETED",
                "referenceId", refId,
                "newBalance", wallet.getBalance()
        ));
    }

    @PostMapping("/wallets/{userId}/simulate-mismatch")
    @Transactional
    public ResponseEntity<Map<String, Serializable>> simulateLedgerMismatch(
            @PathVariable String userId,
            HttpServletRequest request) {

        String clientIp = extractClientIp(request);
        Wallet wallet = walletRepository.findByUserIdentifier(userId)
                .orElseThrow(() -> new IllegalArgumentException("Wallet not found: " + userId));

        BigDecimal ledgerSum = ledgerEntryRepository.findByUserIdentifierOrderByCreatedAtDesc(userId)
                .stream()
                .map(e -> "CREDIT".equals(e.getEntryType()) ? e.getAmount() : e.getAmount().negate())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Intentionally mutate balance without writing a ledger entry
        wallet.setBalance(wallet.getBalance().add(new BigDecimal("500.00")));
        walletRepository.save(wallet);

        telemetryClient.sendEvent(
                "TRANSACTION",
                "LEDGER_MISMATCH",
                "CRITICAL",
                clientIp,
                userId,
                Map.of("walletBalance", wallet.getBalance(), "ledgerSum", ledgerSum)
        );

        return ResponseEntity.ok(Map.of(
                "status", "MISMATCH_TRIGGERED",
                "walletBalance", wallet.getBalance(),
                "ledgerSum", ledgerSum
        ));
    }

    @GetMapping("/wallets/{userId}")
    public ResponseEntity<Wallet> getWallet(@PathVariable String userId) {
        return walletRepository.findByUserIdentifier(userId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}