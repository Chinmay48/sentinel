package com.sentinel.core.agent;

import com.sentinel.core.dto.AgentInvestigationVerdict;
import com.sentinel.core.model.entity.Incident;
import com.sentinel.core.model.enums.IncidentStatus;
import com.sentinel.core.model.enums.Severity;
import com.sentinel.core.repository.IncidentRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Service
public class IncidentInvestigationService {

    private final ChatClient chatClient;
    private final IncidentRepository incidentRepository;

    public IncidentInvestigationService(
            ChatClient.Builder chatClientBuilder,
            ToolCallbackProvider sentinelToolCallbackProvider,
            IncidentRepository incidentRepository) {
        this.chatClient = chatClientBuilder.defaultTools(sentinelToolCallbackProvider)
                .build();
        this.incidentRepository = incidentRepository;
    }

    @Async("aiInvestigationExecutor")
    public void investigateAsync(Long incidentId) {
        log.info(">>> [AI Agent] Starting investigation for Incident #{}", incidentId);

        Incident incident = incidentRepository.findById(incidentId).orElse(null);
        if (incident == null || incident.getStatus() != IncidentStatus.OPEN) {
            log.warn(">>> [AI Agent] Incident #{} not found or not OPEN", incidentId);
            return;
        }

        // Save INVESTIGATING immediately so the UI sees live progress
        incident.setStatus(IncidentStatus.INVESTIGATING);
        incidentRepository.save(incident);

        try {
            String systemPrompt = """
                    You are Sentinel, an autonomous financial security and SRE root-cause investigator.
                    Always call your available read-only investigation tools first to inspect telemetry layers
                    before reaching a conclusion.
                    
                    Rules:
                    1. Separate hard facts retrieved from tools (observedFacts) from your theory (hypothesis).
                    2. Check if high error rates are caused by DB/Infra bottlenecks rather than cyberattacks.
                    3. Check user context (approvedVpn / knownTravel) before recommending blocking a user on impossible travel.
                    4. Choose recommendedAction strictly from: BLOCK_IP, FREEZE_WALLET, TERMINATE_IDLE_DB_SESSIONS, or DISMISS_FALSE_ALARM.
                    """;

            String userPrompt = String.format("""
                    Investigate Incident #%d:
                    - Application ID: %d
                    - Trigger Rule: %s
                    - Initial Severity: %s
                    - Target Identifier: %s
                    
                    Call the relevant tools using appId=%d and targetIdentifier='%s', then return your structured JSON verdict. /no_think
                    """,
                    incident.getId(),
                    incident.getApp().getId(),
                    incident.getTriggerRule(),
                    incident.getSeverity(),
                    incident.getTargetIdentifier(),
                    incident.getApp().getId(),
                    incident.getTargetIdentifier());

            AgentInvestigationVerdict verdict = chatClient.prompt()
                    .system(systemPrompt)
                    .user(userPrompt)
                    .call()
                    .entity(AgentInvestigationVerdict.class);

            if (verdict != null) {
                applyVerdict(incident, verdict);
                log.info(">>> [AI Agent] Completed Incident #{} -> Action: {}, Confidence: {}",
                        incidentId, verdict.recommendedAction(), verdict.confidenceScore());
            }
        } catch (Exception ex) {
            log.error(">>> [AI Agent] Failed for Incident #{}: {}", incidentId, ex.getMessage(), ex);
            recordFallback(incident, ex.getMessage());
        }
    }

    private void applyVerdict(Incident incident, AgentInvestigationVerdict verdict) {
        Map<String, Object> summaryMap = new LinkedHashMap<>();
        summaryMap.put("rootCauseLayer", verdict.rootCauseLayer());
        summaryMap.put("observedFacts", verdict.observedFacts());
        summaryMap.put("hypothesis", verdict.hypothesis());

        incident.setAiSummaryJson(summaryMap);
        incident.setConfidenceScore(verdict.confidenceScore());
        incident.setRecommendedAction(verdict.recommendedAction());
        if (verdict.targetIdentifier() != null && !verdict.targetIdentifier().isBlank()) {
            incident.setTargetIdentifier(verdict.targetIdentifier());
        }
        incident.setSeverity(parseSeverity(verdict.severity(), incident.getSeverity()));
        incident.setStatus(IncidentStatus.AWAITING_APPROVAL);

        Map<String, Object> auditEntry = new LinkedHashMap<>();
        auditEntry.put("timestamp", Instant.now().toString());
        auditEntry.put("actor", "qwen2.5:1.5b");
        auditEntry.put("action", "AI_INVESTIGATION_COMPLETED");
        auditEntry.put("recommendedAction", verdict.recommendedAction());
        auditEntry.put("confidenceScore", verdict.confidenceScore());
        incident.getAuditTrailJson().add(auditEntry);

        incidentRepository.save(incident);
    }

    private void recordFallback(Incident incident, String errorMessage) {
        incident.setStatus(IncidentStatus.AWAITING_APPROVAL);
        incident.setRecommendedAction("MANUAL_REVIEW_REQUIRED");

        Map<String, Object> auditEntry = new LinkedHashMap<>();
        auditEntry.put("timestamp", Instant.now().toString());
        auditEntry.put("actor", "SYSTEM_FALLBACK");
        auditEntry.put("action", "AI_INVESTIGATION_UNAVAILABLE");
        auditEntry.put("details", errorMessage);
        incident.getAuditTrailJson().add(auditEntry);

        incidentRepository.save(incident);
    }

    private Severity parseSeverity(String raw, Severity fallback) {
        if (raw == null) {
            return fallback;
        }
        try {
            return Severity.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}