package com.sentinel.core.controller;

import com.sentinel.core.dto.IncidentResponse;
import com.sentinel.core.service.IncidentEnforcementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/incidents")
@CrossOrigin(origins = "http://localhost:5173")
@RequiredArgsConstructor
public class IncidentController {

    private final IncidentEnforcementService enforcementService;

    @GetMapping
    public ResponseEntity<List<IncidentResponse>> listIncidents() {
        return ResponseEntity.ok(enforcementService.getAllIncidents());
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<IncidentResponse> approve(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body) {

        String operator = (body != null) ? body.get("operator") : "sre-admin";
        return ResponseEntity.ok(enforcementService.approveIncident(id, operator));
    }

    @PostMapping("/{id}/dismiss")
    public ResponseEntity<IncidentResponse> dismiss(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body) {

        String operator = (body != null) ? body.get("operator") : "sre-admin";
        String reason = (body != null) ? body.get("reason") : "Confirmed false alarm";
        return ResponseEntity.ok(enforcementService.dismissIncident(id, operator, reason));
    }
}