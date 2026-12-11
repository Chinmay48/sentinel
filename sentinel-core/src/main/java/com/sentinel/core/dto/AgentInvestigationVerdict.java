package com.sentinel.core.dto;

import java.util.List;

public record AgentInvestigationVerdict(
        String severity,
        double confidenceScore,
        String rootCauseLayer,
        List<String> observedFacts,
        String hypothesis,
        String recommendedAction,
        String targetIdentifier
) {}