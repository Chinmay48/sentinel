-- 1. Registered Client Applications (Plug-and-Play Onboarding)
CREATE TABLE monitored_apps (
                                id              BIGSERIAL PRIMARY KEY,
                                app_name        VARCHAR(100) NOT NULL UNIQUE,
                                api_key_hash    VARCHAR(64)  NOT NULL UNIQUE,
                                webhook_url     VARCHAR(500) NOT NULL,
                                webhook_secret  VARCHAR(128) NOT NULL,
                                active          BOOLEAN      NOT NULL DEFAULT TRUE,
                                created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- 2. Incoming 5-Layer Telemetry Stream
CREATE TABLE telemetry_events (
                                  id              BIGSERIAL PRIMARY KEY,
                                  app_id          BIGINT       NOT NULL REFERENCES monitored_apps(id) ON DELETE CASCADE,
                                  layer           VARCHAR(30)  NOT NULL,
                                  event_type      VARCHAR(100) NOT NULL,
                                  severity        VARCHAR(20)  NOT NULL,
                                  source_ip       VARCHAR(45),
                                  user_identifier VARCHAR(150),
                                  payload_json    JSONB        NOT NULL DEFAULT '{}'::jsonb,
                                  occurred_at     TIMESTAMPTZ  NOT NULL
);

-- Indexes for fast MCP tool investigations & JSONB lookups
CREATE INDEX idx_telemetry_app_ip_time   ON telemetry_events (app_id, source_ip, occurred_at DESC);
CREATE INDEX idx_telemetry_app_user_time ON telemetry_events (app_id, user_identifier, occurred_at DESC);
CREATE INDEX idx_telemetry_layer_time    ON telemetry_events (app_id, layer, occurred_at DESC);
CREATE INDEX idx_telemetry_payload_gin   ON telemetry_events USING GIN (payload_json);

-- 3. Detected Incidents, AI Reasoning & Immutable Audit Log
CREATE TABLE incidents (
                           id                 BIGSERIAL PRIMARY KEY,
                           app_id             BIGINT       NOT NULL REFERENCES monitored_apps(id) ON DELETE CASCADE,
                           trigger_rule       VARCHAR(100) NOT NULL,
                           severity           VARCHAR(20)  NOT NULL,
                           confidence_score   DOUBLE PRECISION,
                           status             VARCHAR(30)  NOT NULL,
                           ai_summary_json    JSONB,
                           recommended_action VARCHAR(255),
                           target_identifier  VARCHAR(150),
                           audit_trail_json   JSONB        NOT NULL DEFAULT '[]'::jsonb,
                           created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                           resolved_at        TIMESTAMPTZ
);

CREATE INDEX idx_incidents_app_status ON incidents (app_id, status, created_at DESC);


INSERT INTO monitored_apps (app_name, api_key_hash, webhook_url, webhook_secret, active)
VALUES (
           'paycore-demo',
           encode(sha256('sentinel_live_paycore_dev_key_2026'::bytea), 'hex'),
           'http://localhost:8081/sentinel/enforce',
           'paycore_hmac_secret_2026',
           TRUE
       );