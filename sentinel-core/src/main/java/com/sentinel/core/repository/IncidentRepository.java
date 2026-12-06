package com.sentinel.core.repository;

import com.sentinel.core.model.entity.Incident;
import com.sentinel.core.model.enums.IncidentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface IncidentRepository extends JpaRepository<Incident, Long> {

    List<Incident> findByAppIdOrderByCreatedAtDesc(Long appId);

    Optional<Incident> findFirstByAppIdAndTriggerRuleAndTargetIdentifierAndStatusIn(
            Long appId,
            String triggerRule,
            String targetIdentifier,
            List<IncidentStatus> statuses
    );
}