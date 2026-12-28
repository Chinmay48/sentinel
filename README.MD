# Sentinel — Autonomous Financial Security & SRE Monitoring System

Sentinel is a plug-and-play monitoring, anomaly detection, and AI root-cause investigation platform built for fintech applications. This repository includes:

- **`sentinel-core` (`:8080`)** — Telemetry ingestion, Redis rule engine, async local-LLM investigation (Ollama + Spring AI), human-in-the-loop approval API, and HMAC-SHA256 webhook enforcement.
- **`paycore-demo` (`:8081`)** — A simulated target fintech API with wallets, append-only ledger entries, a sub-millisecond Redis blocklist filter, scheduled JVM/DB infrastructure metrics shipping, and a signature-verified `/sentinel/enforce` webhook.
- **`sentinel-ui` (`:5173`)** — A live React + TypeScript + Tailwind CSS War-Room dashboard for inspecting AI verdicts, reviewing immutable audit trails, and approving or dismissing remediations.

---

## Problem Statement

Modern fintech systems emit telemetry across multiple layers—authentication, application logs, infrastructure (JVM/DB pools), and financial transactions. During active incidents such as brute-force attacks, rapid transfer velocity spikes, or ledger balance drift:

1. **Alert Fatigue & Slow Triage:** Engineers must manually correlate raw logs, database state, and metrics across services before deciding whether to block an IP or freeze an account.
2. **Unsafe Automation:** Fully autonomous remediation risks blocking legitimate users or freezing valid wallets on false alarms.
3. **Cloud AI Privacy & Latency Constraints:** Sending sensitive financial telemetry to third-party LLM APIs raises data-privacy and cost concerns.

---

## What We Are Building

Sentinel provides an end-to-end **Detect → Investigate → Approve → Enforce** loop that runs completely locally:

- **Real-Time Anomaly Detection:** Redis-backed sliding-window rules flag threats (`BRUTE_FORCE_LOGIN`, `RAPID_TRANSFER_VELOCITY`, `LEDGER_BALANCE_MISMATCH`) in milliseconds.
- **Grounded Local AI Investigation:** A single-pass async agent powered by **Ollama (`qwen2.5:1.5b`)** gathers structured evidence directly from PostgreSQL and produces a JSON verdict separating **observed facts** from its **hypothesis**, complete with a confidence score and recommended action.
- **Human-in-the-Loop Enforcement:** Operators review findings in the War-Room UI and click **Approve & Enforce** or **Dismiss False Alarm**. Every step is recorded in an immutable audit trail.
- **Dual-Layer Enforcement:** Approved actions write a TTL key to shared Redis for instant request blocking and dispatch an **HMAC-SHA256 signed webhook** (`X-Sentinel-Signature`) to the target application.

---

## How We Do It

1. **Telemetry Shipping (Async):** `paycore-demo` sends `SECURITY`, `TRANSACTION`, and scheduled `INFRA` (every 30s) events to `POST /api/v1/ingest` using an `X-API-Key` header. Failure to reach Sentinel never crashes customer traffic.
2. **Rule Evaluation (Redis):** `sentinel-core` evaluates sliding-window thresholds in Redis and opens an `Incident` in PostgreSQL (`OPEN`).
3. **Single-Pass AI Triage (Ollama):** An `@Async` worker (`aiInvestigationExecutor`) transitions the incident to `INVESTIGATING`, gathers compact evidence via `SentinelInvestigationTools` in `< 10 ms`, sends a single structured prompt to `qwen2.5:1.5b`, and saves the `AgentInvestigationVerdict` (`AWAITING_APPROVAL`).
4. **Operator Decision (`sentinel-ui`):** The React dashboard polls `GET /api/v1/incidents` every 5 seconds. Clicking **Approve & Enforce** triggers `POST /api/v1/incidents/{id}/approve`.
5. **Verified Remediation:** `sentinel-core` writes `sentinel:blocklist:{appId}:{target}` to Redis and sends a signed JSON webhook to `paycore-demo`'s `POST /sentinel/enforce`. `paycore-demo` verifies the HMAC-SHA256 signature in constant time (`MessageDigest.isEqual`) before freezing a wallet or acknowledging an IP block.

---

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Backend (`sentinel-core` & `paycore-demo`)** | Java 21, Spring Boot 4, Spring Web, Spring Data JPA, Spring Data Redis, Spring Boot Actuator, Lombok, Jackson 3 (`tools.jackson.databind`) |
| **AI & Tooling** | Spring AI, Ollama (local host, `qwen2.5:1.5b`), MCP-exposed `@Tool` methods (`SentinelInvestigationTools`) |
| **Data & Caching** | PostgreSQL (isolated: `5433` for Sentinel, `5434` for PayCore), Redis (`6379` shared blocklist & rule windows) |
| **Security** | API key ingestion (`X-API-Key`), HMAC-SHA256 webhook signing (`X-Sentinel-Signature`), constant-time digest verification |
| **Frontend (`sentinel-ui`)** | React, TypeScript, Vite, Tailwind CSS v4, `lucide-react` |
| **Infrastructure** | Docker Compose (PostgreSQL & Redis), Maven, npm |

---

## System Architecture Diagram

```mermaid
flowchart LR
    Client["Client / Attacker"] -->|"HTTP (X-Forwarded-For)"| Filter["SentinelBlocklistFilter<br/>(paycore-demo :8081)"]
    Filter -->|"hasKey() check (<2 ms)"| Redis[("Shared Redis<br/>:6379")]
    Filter -->|"Allowed"| PayCore["PayCore REST API<br/>(Auth, Wallets, Transfers)"]
    PayCore --> PayDB[("PayCore PostgreSQL<br/>:5434")]
    PayCore -.->|"Async Telemetry<br/>X-API-Key"| Ingest["POST /api/v1/ingest<br/>(sentinel-core :8080)"]
    Metrics["InfraMetricsShipper<br/>(JVM + HikariCP, 30s)"] -.->|"INFRA Snapshot"| Ingest

    Ingest --> Redis
    Ingest --> SentDB[("Sentinel PostgreSQL<br/>:5433")]
    Ingest -->|"Anomaly Trigger"| Agent["IncidentInvestigationService<br/>(@Async Single-Pass)"]
    Agent -->|"Evidence Gather"| Tools["SentinelInvestigationTools"]
    Tools --> SentDB
    Agent -->|"Structured JSON"| Ollama["Local Ollama<br/>(qwen2.5:1.5b)"]

    UI["Sentinel War-Room UI<br/>(React + Tailwind :5173)"] <-->|"Poll 5s / Approve / Dismiss"| SentAPI["IncidentController"]
    SentAPI --> SentDB
    SentAPI -->|"Write TTL Block Key"| Redis
    SentAPI -->|"POST /sentinel/enforce<br/>HMAC-SHA256"| Webhook["SentinelWebhookController<br/>(paycore-demo :8081)"]
    Webhook -->|"FREEZE_WALLET"| PayDB
```

---

## UML Diagrams

### Sequence Diagram — End-to-End Incident Lifecycle

```mermaid
sequenceDiagram
    actor User as Attacker / User
    participant PC as paycore-demo (:8081)
    participant RD as Shared Redis (:6379)
    participant SC as sentinel-core (:8080)
    participant AI as Ollama (qwen2.5:1.5b)
    participant UI as sentinel-ui (:5173)
    actor Op as Security Operator

    User->>PC: POST /api/wallets/transfer (3x in 10s)
    PC-->>SC: Async POST /api/v1/ingest (TRANSFER_COMPLETED)
    SC->>RD: Increment sliding-window counter
    RD-->>SC: Threshold exceeded (RAPID_TRANSFER_VELOCITY)
    SC->>SC: Save Incident (status = OPEN)
    SC->>AI: Single-pass evidence prompt (@Async)
    AI-->>SC: JSON Verdict (observedFacts, hypothesis, action, confidence)
    SC->>SC: Update Incident (status = AWAITING_APPROVAL)
    UI->>SC: GET /api/v1/incidents (5s poll)
    SC-->>UI: Incident + AI Summary + Audit Trail
    Op->>UI: Click "Approve & Enforce"
    UI->>SC: POST /api/v1/incidents/{id}/approve
    SC->>RD: SET sentinel:blocklist:1:{target} (TTL 1h)
    SC->>PC: POST /sentinel/enforce (X-Sentinel-Signature)
    PC->>PC: Constant-time HMAC-SHA256 check
    PC-->>SC: 200 OK (DELIVERED_200)
    SC-->>UI: Incident (status = RESOLVED, auditTrail updated)
```

### Domain Model Class Diagram

```mermaid
classDiagram
    class Incident {
        +Long id
        +String triggerRule
        +Severity severity
        +Double confidenceScore
        +IncidentStatus status
        +Map aiSummaryJson
        +String recommendedAction
        +String targetIdentifier
        +List auditTrailJson
        +Instant createdAt
        +Instant resolvedAt
    }

    class Wallet {
        +Long id
        +String userIdentifier
        +BigDecimal balance
        +boolean frozen
        +Instant updatedAt
    }

    class LedgerEntry {
        +Long id
        +String userIdentifier
        +String entryType
        +BigDecimal amount
        +String referenceId
        +Instant createdAt
    }

    Wallet "1" --> "*" LedgerEntry : tracks balance via
```

---

## Performance Benchmarks

Measured locally on **AMD Ryzen 5 H-series CPU, 16 GB RAM, no dedicated GPU** (`qwen2.5:1.5b` via Ollama, Dockerized PostgreSQL & Redis):

- **Incident Detection & Reporting Latency:** `226.3 ms` (`POST /api/wallets/user_99/simulate-mismatch` on `paycore-demo` → `sentinel-core` ingestion)
- **Average AI Root-Cause Investigation Time:** `22.01 s` across 3 distinct rule triggers
- **Local LLM Optimization (`qwen3:4b` → `qwen2.5:1.5b`):** Raw inference reduced from `55.03 s` to `4.94 s` (cold) and `0.22 s` (warmed up)

| Incident | Trigger Rule | AI Investigation Time | Confidence | Enforcement Status |
| :--- | :--- | :--- | :--- | :--- |
| `#5` | `BRUTE_FORCE_LOGIN` | `20.17 s` | `85.0%` | `AWAITING_APPROVAL` |
| `#6` | `RAPID_TRANSFER_VELOCITY` | `21.64 s` | `95.0%` | `RESOLVED` (`DELIVERED_200`, Redis verified) |
| `#7` | `LEDGER_BALANCE_MISMATCH` | `24.23 s` | `95.0%` | `AWAITING_APPROVAL` |

---

## Repository Structure

```text
sentinel/
├── docker-compose.yml       # PostgreSQL (5433, 5434) + Redis (6379)
├── sentinel-core/           # Core monitoring, rules, AI agent & approval API (:8080)
├── paycore-demo/            # Target fintech app, telemetry & HMAC webhook (:8081)
└── sentinel-ui/             # React + TypeScript + Tailwind War-Room UI (:5173)
```

---

## Local Setup Guidelines

### Prerequisites

- **Java 21** & Maven
- **Node.js 18+** & npm
- **Docker Desktop** (for PostgreSQL & Redis)
- **Ollama** installed locally on the host machine

### 1. Start Infrastructure (Docker) & Pull Local LLM

```powershell
# Start isolated PostgreSQL instances (5433, 5434) and shared Redis (6379)
docker compose up -d

# Pull and warm up the lightweight local model
ollama pull qwen2.5:1.5b
```

### 2. Run Backend — `sentinel-core` (Port `8080`)

Ensure `sentinel-core/src/main/resources/application.properties` points to `qwen2.5:1.5b`:

```properties
spring.ai.ollama.chat.options.model=qwen2.5:1.5b
```

Start the service:

```powershell
cd sentinel-core
./mvnw spring-boot:run
```

### 3. Run Target App — `paycore-demo` (Port `8081`)

All credentials and keys in `paycore-demo/src/main/resources/application.properties` use environment variable overrides with local dev defaults:

| Environment Variable | Default (Local Dev) | Purpose |
| :--- | :--- | :--- |
| `PAYCORE_DB_URL` | `jdbc:postgresql://localhost:5434/paycore_db` | Isolated PayCore database |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Shared Redis blocklist |
| `SENTINEL_INGEST_URL` | `http://localhost:8080/api/v1/ingest` | Telemetry ingestion endpoint |
| `SENTINEL_API_KEY` | `sentinel_live_paycore_dev_key_2026` | App ingestion auth header |
| `SENTINEL_WEBHOOK_SECRET` | `paycore_hmac_secret_2026` | Shared HMAC-SHA256 secret |

Start the service:

```powershell
cd paycore-demo
./mvnw spring-boot:run
```

On startup, `DataSeeder` creates two balanced wallets (`user_42` with `50000.00` and `user_99` with `25000.00`).

### 4. Run Frontend — `sentinel-ui` (Port `5173`)

```powershell
cd sentinel-ui
npm install
npm run dev
```

Open **`http://localhost:5173`** to view the War-Room dashboard.

---

## Quick Verification Commands (PowerShell)

```powershell
# 1. Inspect seeded wallet
Invoke-RestMethod -Uri "http://localhost:8081/api/wallets/user_42"

# 2. Trigger RAPID_TRANSFER_VELOCITY (3 transfers in <10s)
1..3 | ForEach-Object {
  Invoke-RestMethod -Uri "http://localhost:8081/api/wallets/transfer" `
    -Method Post -ContentType "application/json" `
    -Body '{"userIdentifier":"user_42","amount":100.00}'
}

# 3. Trigger LEDGER_BALANCE_MISMATCH
Invoke-RestMethod -Uri "http://localhost:8081/api/wallets/user_99/simulate-mismatch" -Method Post

# 4. Approve an incident manually (or use the UI at http://localhost:5173)
Invoke-RestMethod -Uri "http://localhost:8080/api/v1/incidents/6/approve" `
  -Method Post -ContentType "application/json" `
  -Body '{"operator":"chinmay"}' | ConvertTo-Json -Depth 6
```

---

## Author

**Chinmay Dilip Takke** — [GitHub @Chinmay48](https://github.com/Chinmay48)