package com.sentinel.core.model.entity;

import com.sentinel.core.model.enums.Severity;
import com.sentinel.core.model.enums.TelemetryLayer;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "telemetry_events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TelemetryEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "app_id", nullable = false)
    private MonitoredApp app;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TelemetryLayer layer;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Severity severity;

    @Column(name = "source_ip", length = 45)
    private String sourceIp;

    @Column(name = "user_identifier", length = 150)
    private String userIdentifier;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload_json", columnDefinition = "jsonb", nullable = false)
    @Builder.Default
    private Map<String, Object> payloadJson = new HashMap<>();

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
}