# banking-mvp

Brazilian banking platform built with **Spring Boot 4 (Java 21)**, with instant **PIX** payments and **boleto bancário** integrated with the **Efí Bank** API. The project was designed around transactional consistency, idempotency, and reliable event delivery, core requirements for systems integrated with the Central Bank of Brazil's payment infrastructure — and includes a complete **identity and security** module (RS256 JWT with key rotation, TOTP MFA, API Keys, RBAC, and auditing).

---

## Table of contents

- [Architecture overview](#architecture-overview)
- [Design decisions](#design-decisions)
- [Main flows](#main-flows)
- [Data model](#data-model)
- [Getting started](#getting-started)
- [Environment variables](#environment-variables)
- [API reference](#api-reference)
- [Architecture Decision Records](#architecture-decision-records)
- [Performance and operations](#performance-and-operations)
- [Roadmap](#roadmap)

---

## Architecture overview

The system follows a layered architecture (**API → Service → Domain → Infrastructure**), with a clear separation between orchestration, business rules, and integration with external systems. Business modules (`account`, `transaction`, `pix`, `boleto`) are supported by cross-cutting modules: **auth** (identity and security), **compliance** (CPF/CNPJ validation), and **shared** (idempotency, outbox, observability, and resilience).

```mermaid
flowchart TD
    subgraph "API Layer (Spring MVC)"
        A[AccountController]
        B[TransactionController / TransactionHistoryController]
        C[PixController / PixWebhookController]
        D[BoletoController / BoletoWebhookController]
        AU[AuthController / ApiKeyController / JwksController]
    end

    subgraph "Security (auth)"
        SECFILTER[JwtAuthenticationFilter + ApiKeyAuthenticationFilter]
        JWT[JwtService — RS256 with key rotation]
        MFA[MfaService — TOTP RFC 6238 + AES-256-GCM]
        RT[RefreshTokenService — rotation + token theft detection]
        LOCK[LockoutService / RedisRateLimiter]
    end

    subgraph "Service Layer"
        AS[AccountService]
        TS[DepositService / WithdrawalService / TransferService]
        PS[PixService / PixKeyService]
        BS[BoletoService]
        IS[IdempotentOperationExecutor]
        OP[OutboxProcessor]
        CP[Cpf/CnpjComplianceService]
    end

    subgraph "Domain"
        ACCT[Account]
        TXN[Transaction]
        PX[PixCharge / PixKey]
        BLT[Boleto]
        IX[IdempotencyKey]
        OX[OutboxEvent]
    end

    subgraph "Infrastructure"
        GW_EFI[EfiPixGateway mTLS]
        GW_EFI_AUTH[EfiPixAuthGateway — OAuth2 + Caffeine]
        GW_EVP[EfiEvpGateway]
        GW_BLT[EfiBoletoGateway mTLS]
        GW_BR[BrasilApiComplianceGateway]
        JPA[(PostgreSQL 17)]
        CACHE[(Caffeine Cache)]
        REDIS[(Redis 7)]
        SCHED[Schedulers + ShedLock]
        OBS[OpenTelemetry → Jaeger / Prometheus → Grafana]
    end

    AU --> SECFILTER --> JWT & MFA & RT
    LOCK --> REDIS
    A --> AS --> ACCT
    B --> TS --> TXN
    C --> PS --> PX
    D --> BS --> BLT
    B --> IS --> IX
    PS --> GW_EFI
    PS --> GW_EFI_AUTH
    PS --> GW_EVP
    BS --> GW_BLT
    CP --> GW_BR
    IS --> JPA
    PS --> OP --> OX
    GW_EFI_AUTH --> CACHE
    SCHED --> JPA
    TS & PS & BS & IS & OP --> OBS
    ACCT & TXN & PX & BLT & OX & IX --> JPA
    C --> PS
    D --> BS
```

### Technical stack

| Layer             | Technology                                               | Justification                                                                               |
| ----------------- | -------------------------------------------------------- | ------------------------------------------------------------------------------------------- |
| Runtime           | Java 21                                                  | LTS with extended support and virtual threads available                                     |
| Framework         | Spring Boot 4 + Spring MVC                               | Mature ecosystem; native integration with JPA, Resilience4j, and Actuator                   |
| HTTP Client       | WebClient (Spring WebFlux)                               | Superior connection management and timeouts vs `RestTemplate`; **mTLS via PKCS#12** support |
| Persistence       | Spring Data JPA + Hibernate                              | ORM mapping of domain aggregates                                                            |
| Migrations        | Flyway                                                   | Deterministic and traceable schema versioning                                               |
| Database          | PostgreSQL 17                                            | ACID guarantees, JSONB, partial indexes, and CHECK constraints for financial invariants     |
| Cache             | Caffeine                                                 | Low-latency in-process cache for OAuth tokens and CNPJ lookups                              |
| Distributed state | Redis 7                                                  | Atomic rate limiting (Lua script), JWT blacklist, lockout, and TOTP replay protection       |
| Security          | Spring Security + JJWT                                   | Asymmetric RS256 JWT with key rotation, JWKS, MFA TOTP (RFC 6238), API Keys, RBAC           |
| Resilience        | Resilience4j (Retry) + Spring Retry                      | Exponential backoff + jitter for PSP; circuit breaker configured (pending activation)       |
| Scheduling        | ShedLock (JDBC LockProvider)                             | Distributed locking for schedulers in multi-instance deployments                            |
| Observability     | Actuator + Prometheus + Grafana + Jaeger + OpenTelemetry | Per-domain metrics, distributed OTLP tracing, log↔trace correlation                         |
| Documentation     | Springdoc (OpenAPI 3)                                    | Swagger UI generated from code                                                              |

---

## Design decisions

| Decision                                   | Motivation                                                                                                        | Trade-off                                                             |
| ------------------------------------------ | ----------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------- |
| **PostgreSQL 17**                          | ACID guarantees for financial data; JSONB, partial indexes, and CHECK constraints                                 | Requires explicit connection pool sizing                              |
| **Spring MVC + WebClient**                 | Synchronous REST API with modern HTTP client and mTLS for PSPs                                                    | Mixed model requires discipline in `.block()` usage                   |
| **Caffeine (local cache)**                 | Sub-millisecond OAuth tokens, no operational cost of Redis                                                        | Cache not shared across instances                                     |
| **Redis 7 (security)**                     | Shared security state across instances: atomic rate limiting, JWT blacklist, progressive lockout, and TOTP replay | Adds infrastructure component with configurable fail-open/fail-closed |
| **JWT RS256 with key rotation**            | Asymmetric signature verifiable via JWKS; dual parser (current + previous) on rotation                            | RSA keys on disk; migration to Vault/KMS recommended in production    |
| **MFA TOTP in-house (RFC 6238)**           | AES-256-GCM secret, replay protection per slot in Redis, constant-time comparison                                 | Custom cryptographic code requires rigorous testing (covered)         |
| **Transactional Outbox**                   | Guaranteed event delivery without distributed transactions; dispatcher registry with exponential retry            | Eventual consistency with polling window (5s by default)              |
| **Database-based idempotency**             | Safe retries on all mutating operations; claim via `INSERT ... ON CONFLICT DO NOTHING` + polling winner/loser     | Additional write per mutating request                                 |
| **Optimistic locking**                     | `@Version` on aggregate roots; low cost in low-contention scenarios                                               | Retries under high contention                                         |
| **Pessimistic locking on transfers**       | `SELECT FOR UPDATE` on accounts in ascending UUID order eliminates circular wait                                  | Longer lock retention                                                 |
| **Flyway for entire schema**               | Versioned and auditable history of all tables                                                                     | Schema changes require explicit migration                             |
| **Resilience4j (Retry + Circuit Breaker)** | Tolerance to transient failures and PSP failure isolation                                                         | Retries increase load on an already degraded PSP                      |
| **ShedLock for schedulers**                | Safe expiration/cleanup jobs in multi-instance; paginated processing with `REQUIRES_NEW` per item                 | Dependency on `shedlock` table                                        |
| **No message broker**                      | The Outbox replaces Kafka/RabbitMQ, reducing operational complexity                                               | Throughput limited to processor polling                               |

---

## Main flows

### Deposit

The deposit is idempotent by design. The `IdempotentOperationExecutor` acts as a gatekeeper: if the key was already processed, it returns the stored response without touching the financial database. Only new keys result in a credit, executed under optimistic locking (`@Version`) with retry via a dedicated `RetryTemplate` (exponential backoff + jitter).

```mermaid
sequenceDiagram
    participant C as Client
    participant API as TransactionController
    participant IDEM as IdempotentOperationExecutor
    participant DEPS as DepositService
    participant REPO as AccountRepository
    participant ACCT as Account
    participant TXN as TransactionRepository
    participant DB as PostgreSQL

    C->>API: POST /transactions/deposit<br/>X-Idempotency-Key: uuid
    API->>IDEM: execute(key, action)
    IDEM->>IDEM: claimKey(key)?<br/>INSERT ... ON CONFLICT DO NOTHING
    alt Key already exists
        IDEM->>API: stored response (TransactionResponse)
        API->>C: 201 Created
    else New key
        IDEM->>DEPS: deposit(key, request)
        DEPS->>REPO: findById(accountId) + @Version (optimistic lock)
        REPO->>DB: SELECT account
        DB->>REPO: account row
        DEPS->>ACCT: credit(amount)
        ACCT->>ACCT: balance += amount
        DEPS->>TXN: save(Transaction)
        TXN->>DB: INSERT transaction
        DB->>TXN: committed
        DEPS->>IDEM: completeKey(key, response)
        DEPS->>API: TransactionResponse
        API->>C: 201 Created
    end
```

> 🔄 **Contention:** if two concurrent deposits hit the same account, optimistic locking (`@Version`) rejects one and the `depositLockRetryTemplate` re-executes with exponential backoff + jitter — without losing the update.

---

### PIX charge creation

The charge is persisted locally as `PENDING` before the call to the PSP. This ensures traceability even in the face of timeouts in communication with Efí Bank: the record exists and can be reconciled.

```mermaid
sequenceDiagram
    participant C as Client
    participant API as PixController
    participant IDEM as IdempotentOperationExecutor
    participant SVC as PixService
    participant REPO as PixChargeRepository
    participant GW as EfiPixGateway
    participant AUTH as EfiPixAuthGateway
    participant EFI as Efí Bank API
    participant DB as PostgreSQL

    C->>API: POST /pix/accounts/{id}/charges<br/>X-Idempotency-Key: uuid
    API->>IDEM: execute(key, action)
    alt Idempotency hit
        IDEM->>API: stored PixChargeResponse
        API->>C: 201 Created
    else New key
        API->>SVC: createCharge(accountId, request, key)
        SVC->>REPO: save(PixCharge{status: PENDING})
        REPO->>DB: INSERT pix_charges
        SVC->>AUTH: getAccessToken()
        AUTH-->>SVC: Bearer token (Caffeine cache)
        SVC->>GW: createCharge(request)
        GW->>EFI: PUT /v2/cob/{txid}
        EFI-->>GW: { location, copyPaste }
        GW-->>SVC: PixChargeCreationResponse
        SVC->>REPO: enrich(qrCode, copyPaste)
        REPO->>DB: UPDATE pix_charges
        SVC->>IDEM: completeKey(key, response)
        SVC->>API: PixChargeResponse
        API->>C: 201 + Location
    end
```

---

### PIX webhook

The webhook endpoint is protected by IP allowlist (Efí Bank), per the BACEN specification for PIX notifications. Payment confirmation updates the charge and credits the account balance atomically.

```mermaid
sequenceDiagram
    participant EFI as Efí Bank
    participant CTRL as PixWebhookController
    participant SVC as PixService
    participant REPO as PixChargeRepository
    participant ACCT as AccountRepository
    participant DB as PostgreSQL

    EFI->>CTRL: POST /v1/pix/webhook/pix<br/>X-Forwarded-For: 34.193.116.226
    CTRL->>CTRL: IP allowlist verification
    alt IP not authorized
        CTRL-->>EFI: 403 Forbidden
    else IP authorized
        CTRL->>SVC: processWebhookPayment(txid, timestamp, idempotencyKey)
        SVC->>REPO: findByTxid(txid)
        REPO->>DB: SELECT pix_charges WHERE txid = ?
        DB->>REPO: PixCharge row
        SVC->>SVC: charge.markAsPaid(timestamp)
        SVC->>REPO: save(charge)
        SVC->>ACCT: credits account balance
        ACCT->>DB: UPDATE accounts / INSERT transaction
        DB->>SVC: committed
        CTRL-->>EFI: 200 OK
    end
```

---

### Transfer between accounts

Transfers concentrate the highest contention in the system. The `TransferService` acquires pessimistic locks on **ascending UUID order**, a classic resource ordering technique that eliminates the possibility of circular wait between concurrent transfers on the same account pair.

```mermaid
flowchart TD
    START[POST /transactions/transfer] --> LOOKUP["Find origin and destination accounts by ID"]
    LOOKUP --> SORT["Sort UUIDs ascending: min → max"]
    SORT --> LOCK1["Acquire PESSIMISTIC_WRITE lock on account A (min UUID)"]
    LOCK1 --> LOCK2["Acquire PESSIMISTIC_WRITE lock on account B (max UUID)"]
    LOCK2 --> VALIDATE["Validate ACTIVE status on both accounts"]
    VALIDATE --> CHECK["Verify origin balance >= transfer amount"]
    CHECK --> DEBIT["Debit origin account"]
    DEBIT --> CREDIT["Credit destination account"]
    CREDIT --> TXNS["Persist both Transactions in the same DB transaction"]
    TXNS --> COMMIT["COMMIT"]
    COMMIT --> RESP["201 TransactionResponse (debit leg)"]
    CHECK -->|Insufficient balance| REJECT["422 Insufficient Funds"]
```

---

## Data model

The model separates business entities (accounts and transactions), payment instruments (PIX and boletos), and cross-cutting infrastructure (idempotency and outbox).

```mermaid
erDiagram
    accounts {
        uuid id PK
        char8 account_number UK
        varchar20 type
        varchar20 status
        numeric19_4 balance
        char3 currency_code
        varchar255 holder_name
        varchar18 document_number
        varchar255 email
        timestamptz created_at
        timestamptz updated_at
        uuid created_by
        uuid updated_by
        bigint version
    }

    transactions {
        uuid id PK
        uuid account_id FK
        uuid counterpart_account_id FK "nullable"
        varchar20 type
        varchar20 status
        numeric19_4 amount
        char3 currency_code
        varchar500 description
        varchar255 idempotency_key
        varchar255 reference_id
        timestamptz created_at
        timestamptz updated_at
        uuid created_by
        uuid updated_by
        bigint version
    }

    idempotency_keys {
        varchar100 owner_id PK
        varchar100 idempotency_key PK
        text response_body
        varchar20 status
        varchar50 operation_type
        timestamptz created_at
        timestamptz expires_at
    }

    outbox_events {
        uuid id PK
        varchar100 event_type
        varchar255 aggregate_id
        jsonb payload
        varchar20 status
        int attempts
        timestamptz last_attempt_at
        timestamptz next_attempt_at
        timestamptz processed_at
        timestamptz created_at
    }

    pix_charges {
        uuid id PK
        varchar35 txid UK
        uuid account_id FK
        numeric19_4 amount
        varchar200 payer_name
        varchar14 payer_cpf_cnpj
        text qr_code
        text copy_paste
        varchar20 status
        timestamptz expires_at
        timestamptz paid_at
        timestamptz created_at
        timestamptz updated_at
        uuid created_by
        uuid updated_by
        bigint version
    }

    pix_keys {
        uuid id PK
        uuid account_id FK
        varchar10 type
        varchar77 value
        varchar10 status
        timestamptz created_at
        timestamptz updated_at
        uuid created_by
        uuid updated_by
        bigint version
    }

    boletos {
        uuid id PK
        uuid account_id FK
        varchar200 payer_name
        varchar14 payer_document
        numeric19_4 amount
        date due_date
        varchar500 description
        bigint provider_charge_id UK
        text barcode
        text billet_link
        text pdf_url
        varchar20 status
        timestamptz paid_at
        timestamptz created_at
        timestamptz updated_at
        uuid created_by
        uuid updated_by
        bigint version
    }

    accounts ||--o{ transactions : "origin"
    accounts ||--o{ transactions : "counterparty"
    accounts ||--o{ pix_charges : "creates"
    accounts ||--o{ pix_keys : "registers"
    accounts ||--o{ boletos : "issues"
    transactions ||--o{ idempotency_keys : "identified by"
    pix_charges ||--o{ outbox_events : "generates"
```

### Authentication and audit data model

````mermaid
erDiagram
    users {
        uuid id PK
        varchar email UK
        text password_hash
        varchar status
        boolean mfa_enabled
        text mfa_secret_encrypted
        timestamptz locked_until
        int failed_login_attempts
        timestamptz created_at
        timestamptz deleted_at
    }

    roles {
        uuid id PK
        varchar name UK
        text_array permissions
        boolean mfa_required
    }

    refresh_tokens {
        uuid id PK
        uuid user_id FK
        uuid family_id "rotation chain"
        uuid replaced_by_token_id
        text token_hash
        varchar status
        timestamptz expires_at
    }

    api_keys {
        uuid id PK
        uuid user_id FK
        varchar key_prefix "5 chars for lookup"
        text key_hash
        text_array scopes
        inet allowed_ips
        uuid rotated_from_key_id
        timestamptz expires_at
        timestamptz last_used_at
    }

    audit_log {
        uuid id PK
        varchar event_type
        uuid user_id
        varchar ip_hash "SHA-256 truncated"
        varchar email_hash
        varchar trace_id
        varchar span_id
        jsonb details
        timestamptz created_at
    }

    mfa_backup_codes {
        uuid id PK
        uuid user_id FK
        text code_hash "SHA-256"
        boolean used
        timestamptz used_at
    }

    user_roles {
        uuid user_id FK
        uuid role_id FK
    }

    shedlock {
        varchar name PK
        timestamptz lock_until
        timestamptz locked_at
        varchar locked_by
    }

    users ||--o{ user_roles : ""
    roles ||--o{ user_roles : ""
    users ||--o{ refresh_tokens : ""
    users ||--o{ api_keys : ""
    users ||--o{ audit_log : ""
    users ||--o{ mfa_backup_codes : ""

---

## Getting started

### Prerequisites

- Java 21
- Maven 3.9+ (wrapper included: `./mvnw` / `mvnw.cmd`)
- Docker Compose (PostgreSQL 17, Redis 7, Prometheus, Grafana, Jaeger)
- Efí Bank sandbox credentials: client ID, client secret, and PKCS#12 certificate

### Local setup

**1. Configure environment variables**

```bash
cp .env.example .env.local
# Fill in .env.local:
#   - POSTGRES_*
#   - EFI_CLIENT_ID / EFI_CLIENT_SECRET
#   - EFI_CERT_PATH / EFI_CERT_PASSWORD
#   - EFI_WEBHOOK_URL (use ngrok or similar in local development)
````

**2. Start infrastructure**

```bash
docker compose up -d
```

This starts PostgreSQL 17, Redis 7, Prometheus, Grafana, and Jaeger.

**3. Run the application**

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

### 4. Run the tests

**Important:** All test execution commands must run in the same shell session where environment variables were exported. Exporting variables in one shell and running Maven in another does not preserve them.

**Integration tests** (require Docker for Testcontainers + trust store):
```bash
# 1. Export required variables (from .env or your secret source)
export EFI_TRUSTSTORE_PATH=src/test/resources/test-cert.p12
export EFI_TRUSTSTORE_PASSWORD=changeit

# 2. Run integration tests
./mvnw test -Dspring.profiles.active=integration-test
```

**E2E tests against Efí Bank sandbox** (require real credentials + trust store with Efí Bank server CA):
```bash
# 1. Export all required variables (from .env or your secret source)
export EFI_CLIENT_ID='...'
export EFI_CLIENT_SECRET='...'
export EFI_CERT_PATH='file:/path/to/certificate.p12'
export EFI_CERT_PASSWORD=''
export EFI_PIX_KEY='...'
export EFI_WEBHOOK_URL='https://example.com/webhook/pix?ignorar='
export EFI_BOLETO_NOTIFICATION_URL='https://example.com/webhook/boleto'

# 2. Use the JDK cacerts truststore (contains Efí Bank server CA)
export EFI_TRUSTSTORE_PATH=/path/to/java/lib/security/cacerts
export EFI_TRUSTSTORE_PASSWORD=changeit

# 3. Run E2E tests
./mvnw test -Dspring.profiles.active=e2e-test
```

**Unit tests only** (no infrastructure, no credentials required):
```bash
./mvnw test
```

**Architecture tests** (part of the suite, no external infrastructure):
```bash
./mvnw test -Dtest='*ArchitectureTest,*' -DfailIfNoTests=false
```

**k6 load tests** (require the application running in dev profile + k6 installed):
```bash
# Scenarios live in tests/load/
k6 run tests/load/login.js
k6 run tests/load/pix-charge.js
k6 run tests/load/deposit-transfer.js
k6 run tests/load/pix-webhook.js
```

**Complete local test suite** — unit + integration + E2E + architecture:
```bash
export EFI_TRUSTSTORE_PATH=src/test/resources/test-cert.p12
export EFI_TRUSTSTORE_PASSWORD=changeit
./mvnw test -Dspring.profiles.active=integration-test
```

### Local testing vs CI testing

The complete local test suite includes **all** applicable test categories:

| Test category | Executed locally? | Executed in CI? | Reason for CI exclusion |
|---------------|-------------------|-----------------|-------------------------|
| Unit tests | Yes | Yes | — |
| Integration tests (Testcontainers) | Yes | Yes | — |
| Architecture tests | Yes | Yes | — |
| E2E tests (Efí Bank sandbox) | Yes | **No** | Requires real Efí Bank sandbox credentials and network access |
| k6 load / stress / performance | Yes | **No** | Requires k6 binary and a running application endpoint |

E2E tests and k6 load tests **must remain executable locally** even though they are excluded from standard GitHub Actions CI. They are not disabled, not excluded by build configuration, and their source files must not be deleted.

CI runs `./mvnw test` against the default profile. Because integration tests require `EFI_TRUSTSTORE_PATH` and `EFI_TRUSTSTORE_PASSWORD`, CI must provide these system properties for integration tests to execute successfully.

### Infrastructure endpoints

| Service              | Address                                     |
| -------------------- | ------------------------------------------- |
| Application          | `http://localhost:8085`                     |
| PostgreSQL           | `localhost:5434`                            |
| Redis                | `localhost:6379`                            |
| Swagger UI           | `http://localhost:8085/swagger-ui.html`     |
| Health check         | `http://localhost:8085/actuator/health`     |
| Prometheus metrics   | `http://localhost:8085/actuator/prometheus` |
| Prometheus UI        | `http://localhost:9090`                     |
| Grafana              | `http://localhost:3000`                     |
| Jaeger UI            | `http://localhost:16686`                    |
| Jaeger OTLP (traces) | `localhost:4318`                            |

---

## Code Quality & Toolchain

banking-mvp uses an enterprise-grade, configurable code quality toolchain. The toolchain was introduced to **establish visibility into code quality and enforce standards for future changes**. Existing violations were intentionally **not** remediated during this implementation; they are reported as legacy findings and do not block the build.

### Toolchain overview

| Tool                          | Responsibility                                   | Config                                                 |
| ----------------------------- | ------------------------------------------------ | ------------------------------------------------------ |
| Maven Enforcer                | Java/Maven version, dependency convergence       | `pom.xml`                                              |
| Maven Compiler                | `-Xlint:all` warnings, Java 21 release mode      | `pom.xml`                                              |
| Spotless + Google Java Format | Code formatting (apply + verify)                 | `pom.xml`                                              |
| Checkstyle                    | Naming, imports, whitespace, Javadoc, complexity | `.quality/checkstyle/`                                 |
| PMD + CPD                     | Code smells, complexity, copy-paste detection    | `.quality/pmd/pmd.xml`                                 |
| SpotBugs + FindSecBugs        | Bytecode defects, null, concurrency, security    | `.quality/spotbugs/`                                   |
| JaCoCo                        | Test coverage (XML + HTML reports)               | `pom.xml` (coverage profile)                           |
| Javadoc + DocLint             | API documentation generation and validation      | `pom.xml` (javadoc profile)                            |
| ArchUnit                      | Layer boundaries, package dependencies           | `src/test/java/.../architecture/ArchitectureTest.java` |
| Revapi                        | API compatibility (declared, not bound)          | `pom.xml` (pluginManagement)                           |
| OWASP Dependency-Check        | Dependency vulnerability analysis                | `.quality/dependency-check/suppressions.xml`           |
| CycloneDX                     | SBOM generation                                  | `pom.xml` (security profile)                           |
| PIT                           | Mutation testing                                 | `pom.xml` (mutation profile)                           |
| SonarQube                     | Centralized quality layer (external server)      | CLI / `sonar-maven-plugin`                             |

### Developer commands

All commands run from the repository root using the Maven wrapper (`./mvnw`). Commands marked **report-only** run the analyzers and produce reports without failing on existing legacy violations.

| Command                                                       | Purpose                                     | Modifies files? | Generates reports?                    | Fails on legacy violations?              |
| ------------------------------------------------------------- | ------------------------------------------- | --------------- | ------------------------------------- | ---------------------------------------- |
| `./mvnw -q compile`                                           | Compile main sources (with `-Xlint:all`)    | No              | No                                    | No                                       |
| `./mvnw verify -DskipTests`                                   | Build + Checkstyle (report-only)            | No              | `target/checkstyle-result.xml`        | No                                       |
| `./mvnw spotless:apply`                                       | Auto-format sources with Google Java Format | **Yes**         | No                                    | N/A                                      |
| `./mvnw spotless:check`                                       | Verify formatting without modifying files   | No              | Console output                        | Yes (legacy failures allowed in CI via ` |     | true`) |
| `./mvnw pmd:check`                                            | PMD static analysis (report-only)           | No              | `target/pmd.xml`                      | No                                       |
| `./mvnw spotbugs:check`                                       | SpotBugs + FindSecBugs bytecode analysis    | No              | `target/spotbugs.xml`                 | No                                       |
| `./mvnw javadoc:javadoc -Ddoclint=all`                        | Generate API docs with DocLint              | No              | `target/site/apidocs/`                | No (failOnError=false)                   |
| `./mvnw test -Dtest='*ArchitectureTest,*'`                    | ArchUnit architectural validation           | No              | Surefire reports                      | No (rules pass on current code)          |
| `./mvnw -P coverage verify -DskipTests`                       | JaCoCo coverage report                      | No              | `target/site/jacoco/`                 | No (20% thresholds)                      |
| `./mvnw -P quality verify`                                    | Full quality gate (fail-fast)               | No              | All analyzer reports                  | **Yes** (opt-in, post-baseline)          |
| `./mvnw -P security dependency-check:check`                   | Dependency vulnerability scan               | No              | `target/dependency-check-report.html` | No                                       |
| `./mvnw -P security cyclonedx:makeAggregateBom`               | Generate CycloneDX SBOM                     | No              | `target/cyclonedx-*`                  | No                                       |
| `./mvnw -P mutation org.pitest:pitest-maven:mutationCoverage` | PIT mutation testing (independent)          | No              | `target/pit-reports/`                 | No                                       |

> **Note on local execution:** This environment runs JDK 25 while the project targets Java 21. Several bytecode/class-file-based tools (PMD, SpotBugs, JaCoCo report, PIT, Spotless) depend on internal JDK/`javac` APIs that changed between JDK 21 and JDK 25, so they may not execute locally. They are verified to run under JDK 21 in CI. The configuration is valid and version-pinned.

### CI/CD pipeline

The GitHub Actions workflow (`.github/workflows/ci.yml`) runs these stages:

1. **Build and test** — `./mvnw test` (JDK 21), uploads Surefire reports.
2. **Quality & static analysis** — Checkstyle, PMD, SpotBugs (report-only), Spotless check (findings allowed), ArchUnit, JaCoCo coverage. Reports uploaded as `quality-reports` artifact.
3. **Dev-profile guard** — fails if `spring.profiles.active=dev` for production target.
4. **Vulnerability scan** — Trivy filesystem scan (CRITICAL/HIGH block).
5. **Docker build & push** — to GHCR on `main`.

Separate, on-demand workflows:

- `.github/workflows/mutation.yml` — PIT mutation testing (expensive, independent).
- `.github/workflows/security.yml` — OWASP Dependency-Check + CycloneDX SBOM (expensive, independent).

### Quality gates and baseline strategy

- **Default build (`./mvnw verify`)**: analyzers run **report-only** (`failOnViolation=false`, `failOnError=false`). Legacy findings are reported but never block the build.
- **Coverage threshold**: 20% (instruction/line/class) — deliberately low so existing gaps don't block the build; raise over time.
- **Opt-in full gate**: `./mvnw -P quality verify` enables `failOnViolation=true` for Checkstyle/PMD/SpotBugs. Intended for use only after a baseline is accepted.
- **No `-Werror`**: compiler warnings are shown but do not fail the build.

### Reports and artifacts

| Tool                    | Report location                                                        |
| ----------------------- | ---------------------------------------------------------------------- |
| Checkstyle              | `target/checkstyle-result.xml`                                         |
| PMD                     | `target/pmd.xml`                                                       |
| SpotBugs                | `target/spotbugs.xml`                                                  |
| JaCoCo (execution data) | `target/jacoco-data/` / `target/site/jacoco/`                          |
| Javadoc                 | `target/site/apidocs/`                                                 |
| Dependency-Check        | `target/dependency-check-report.html`, `target/dependency-check.sarif` |
| CycloneDX SBOM          | `target/cyclonedx-*.{json,xml}`                                        |
| PIT                     | `target/pit-reports/`                                                  |
| Surefire                | `target/surefire-reports/`                                             |

### Technical decisions

- **Tool versions pinned** in `pom.xml` properties; versions were selected to resolve in the project's repository.
- **No application source files were modified** — no reformatting, no violation fixes, no Javadoc additions.
- **Checkstyle/PMD/SpotBugs/Spotless exclusions** are narrow and justified in `.quality/` (generated sources, DTOs, configuration, fixtures).
- **Revapi** is declared in `pluginManagement` but not bound; the `revapi-java` analyzer is unavailable in this environment, and this application JAR has no external API consumers, so activation is deferred.
- **SonarQube** is prepared for integration (project key, source/test paths, JaCoCo, exclusions) but requires an external SonarQube server; connection details are supplied via environment variables/CLI, never hardcoded.
- **No credentials are stored** in configuration; all external-service authentication uses secrets/environment variables.

### Future technical debt remediation

This implementation establishes quality infrastructure only. It does **not** remediate existing technical debt. The distinction is:

- **Configuration complete**: the toolchain is installed, configured, executable, and reporting findings.
- **Codebase compliance**: not yet achieved; existing violations (formatting, style, PMD, SpotBugs, Javadoc, coverage, architecture) remain as legacy findings.

Future initiatives should: establish per-tool baselines, enable `failOnViolation=true` incrementally (new-code quality gates), raise the JaCoCo threshold, activate Revapi with a released baseline, and wire SonarQube to a hosted server.

---

## Environment variables

Business endpoints require `Authorization: Bearer <jwt>` or `Authorization: Bearer bk_<api-key>` (API Keys with scopes). Public endpoints: registration, login, password reset, webhooks (IP-restricted) and JWKS. Administrative access to `/actuator/**` requires the `ACTUATOR_ADMIN` role.

| Variable                        | Required | Example                                      | Purpose                                                                 |
| ------------------------------- | -------- | -------------------------------------------- | ----------------------------------------------------------------------- |
| `POSTGRES_DB`                   | Yes      | `banking-mvp-db`                             | Database name                                                           |
| `POSTGRES_USER`                 | Yes      | `banking-mvp`                                | Database user                                                           |
| `POSTGRES_PASSWORD`             | Yes      | `<strong-password>`                          | Database password                                                       |
| `EFI_CLIENT_ID`                 | Yes      | `Client_Id_...`                              | Efí Bank OAuth client ID                                                |
| `EFI_CLIENT_SECRET`             | Yes      | `Client_Secret_...`                          | Efí Bank OAuth client secret                                            |
| `EFI_CERT_PATH`                 | Yes      | `file:./certs/cert.p12`                      | PKCS#12 certificate path                                                |
| `EFI_CERT_PASSWORD`             | No       | `<certificate-password>`                     | Certificate password (empty if none)                                    |
| `EFI_WEBHOOK_URL`               | Yes      | `https://<public-host>/v1/pix/webhook`       | Public URL for PIX callbacks                                            |
| `EFI_PIX_KEY`                   | No       | `<pix-key>`                                  | Default PIX key for charge creation                                     |
| `EFI_BOLETO_NOTIFICATION_URL`   | No       | `https://<public-host>/v1/boleto/webhook`    | Webhook URL for boleto notifications                                    |
| `EFI_TRUSTSTORE_PATH`           | Yes*     | `src/test/resources/test-cert.p12`           | PKCS#12 truststore for Efí Bank server certificate validation (*required for integration and E2E tests) |
| `EFI_TRUSTSTORE_PASSWORD`       | Yes*     | `changeit`                                   | Truststore password (*required for integration and E2E tests)           |
| `JWT_PRIVATE_KEY_PATH`          | No       | `./keys/private.pem`                         | Path to RS256 private key                                               |
| `JWT_PUBLIC_KEY_PATH`           | No       | `./keys/public.pem`                          | Path to RS256 public key                                                |
| `AUTH_ENCRYPTION_KEY`           | Yes*     | `<base64 of 32 bytes>`                       | AES-256-GCM key to encrypt TOTP secrets (*required for MFA)             |
| `MANAGEMENT_USER` / `MANAGEMENT_PASSWORD` | Yes | `admin` / `********` | Basic auth for metrics endpoint (`/actuator/prometheus`)                |

---

## API reference

Business endpoints require `Authorization: Bearer <jwt>` or `Authorization: Bearer bk_<api-key>` (API Keys with scopes). Public endpoints: registration, login, password reset, webhooks (IP-restricted) and JWKS. Administrative access to `/actuator/**` requires the `ACTUATOR_ADMIN` role.

### Authentication

| Method | Path                                  | Description                                             | Public |
| ------ | ------------------------------------- | ------------------------------------------------------- | ------ |
| `POST` | `/api/v1/auth/register`               | Register user (email verification)                      | Yes    |
| `POST` | `/api/v1/auth/login`                  | Login (access + refresh token; MFA when enabled)        | Yes    |
| `POST` | `/api/v1/auth/refresh`                | Rotate refresh token (reuse revokes the family)         | No     |
| `POST` | `/api/v1/auth/logout`                 | Revoke current session (blacklist by jti in Redis)      | No     |
| `POST` | `/api/v1/auth/logout/all`             | Revoke all user sessions                                | No     |
| `POST` | `/api/v1/auth/password/reset`         | Request reset (hashed token, TTL 15 min)                | Yes    |
| `POST` | `/api/v1/auth/password/reset/confirm` | Confirm reset with token + new password                 | Yes    |
| `POST` | `/api/v1/auth/password/change`        | Change authenticated password (history of 10 passwords) | No     |
| `GET`  | `/api/v1/auth/me`                     | Profile of authenticated user                           | No     |
| `GET`  | `/.well-known/jwks.json`              | Public key for JWT verification (JWKS)                  | Yes    |

### API Keys

| Method   | Path                                | Description                                                            |
| -------- | ----------------------------------- | ---------------------------------------------------------------------- |
| `POST`   | `/api/v1/auth/api-keys`             | Create API key (`bk_` + 32 bytes base64url; value displayed only once) |
| `GET`    | `/api/v1/auth/api-keys`             | List API keys                                                          |
| `GET`    | `/api/v1/auth/api-keys/{id}`        | Get API key details                                                    |
| `POST`   | `/api/v1/auth/api-keys/{id}/rotate` | Rotate with grace period                                               |
| `DELETE` | `/api/v1/auth/api-keys/{id}`        | Revoke API key                                                         |

### Accounts

| Method | Path                                 | Description                                                      |
| ------ | ------------------------------------ | ---------------------------------------------------------------- |
| `POST` | `/accounts`                          | Open new account                                                 |
| `GET`  | `/accounts/{accountId}`              | Get account details                                              |
| `GET`  | `/accounts/{accountId}/transactions` | Get account transaction history                                  |
| `POST` | `/accounts/{accountId}/block`        | Block account (`ACTIVE → BLOCKED`)                               |
| `POST` | `/accounts/{accountId}/unblock`      | Unblock account (`BLOCKED → ACTIVE`)                             |
| `POST` | `/accounts/{accountId}/close`        | Close account (`ACTIVE/BLOCKED → CLOSED`, requires zero balance) |

<details>
<summary><strong>POST /accounts: example</strong></summary>

**Request:**

```json
{
    "holderName": "Jane Doe",
    "email": "jane@example.com",
    "documentNumber": "12345678901",
    "type": "CHECKING"
}
```

**Response `201 Created`:**

```json
{
    "accountId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
    "accountNumber": "0001-2345",
    "type": "CHECKING",
    "holderName": "Jane Doe",
    "email": "jane@example.com",
    "status": "ACTIVE",
    "balance": 0.0,
    "currency": "BRL",
    "createdAt": "2024-06-15T09:00:00Z"
}
```

</details>

---

### Transactions

All transaction endpoints require the `X-Idempotency-Key: <uuid>` header.

| Method | Path                       | Description                     | Idempotent |
| ------ | -------------------------- | ------------------------------- | ---------- |
| `POST` | `/transactions/deposit`    | Credit funds to account         | Yes        |
| `POST` | `/transactions/withdrawal` | Debit funds from account        | Yes        |
| `POST` | `/transactions/transfer`   | Transfer funds between accounts | Yes        |

<details>
<summary><strong>POST /transactions/transfer: example</strong></summary>

**Request:**

```json
{
    "originAccountId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
    "destinationAccountId": "1a2b3c4d-5e6f-7a8b-9c0d-1e2f3a4b5c6d",
    "amount": 300.0,
    "currency": "BRL",
    "description": "Invoice #123 payment"
}
```

**Response `201 Created`:**

```json
{
    "transactionId": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
    "accountId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
    "counterpartAccountId": "1a2b3c4d-5e6f-7a8b-9c0d-1e2f3a4b5c6d",
    "type": "TRANSFER_DEBIT",
    "amount": 300.0,
    "currency": "BRL",
    "status": "COMPLETED",
    "createdAt": "2024-06-15T12:00:00Z"
}
```

</details>

---

### PIX

| Method   | Path                                       | Description                                                | Idempotent |
| -------- | ------------------------------------------ | ---------------------------------------------------------- | ---------- |
| `POST`   | `/pix/accounts/{accountId}/charges`        | Create PIX charge (QR Code)                                | Yes        |
| `GET`    | `/pix/accounts/{accountId}/charges/{txid}` | Get PIX charge                                             | n/a        |
| `DELETE` | `/pix/accounts/{accountId}/charges/{txid}` | Cancel pending charge                                      | n/a        |
| `POST`   | `/pix/accounts/{accountId}/keys`           | Register PIX key                                           | n/a        |
| `GET`    | `/pix/accounts/{accountId}/keys`           | List PIX keys                                              | n/a        |
| `DELETE` | `/pix/accounts/{accountId}/keys/{keyId}`   | Remove PIX key                                             | n/a        |
| `POST`   | `/v1/pix/webhook`                          | Webhook registration probe                                 | n/a        |
| `POST`   | `/v1/pix/webhook/pix`                      | PIX payment notification (IP-restricted) — credits account | n/a        |

<details>
<summary><strong>POST /pix/accounts/{accountId}/charges: example</strong></summary>

**Request:**

```json
{
    "amount": 150.0,
    "payerName": "John Doe",
    "payerCpfCnpj": "12345678901"
}
```

**Response `201 Created`:**

```json
{
    "txid": "A1B2C3D4E5F6G7H8I9J0K1L2M3",
    "accountId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
    "amount": 150.0,
    "status": "PENDING",
    "copyPaste": "00020101021226870014br.gov.bcb.pix...",
    "expiresAt": "2024-06-15T11:30:00Z",
    "createdAt": "2024-06-15T11:00:00Z"
}
```

</details>

---

### Boletos

| Method | Path                         | Description                                                       | Idempotent |
| ------ | ---------------------------- | ----------------------------------------------------------------- | ---------- |
| `POST` | `/boletos`                   | Issue new boleto                                                  | Yes        |
| `GET`  | `/boletos/{boletoId}`        | Get boleto                                                        | n/a        |
| `POST` | `/v1/boleto/webhook`         | Webhook registration probe (IP-restricted)                        | n/a        |
| `POST` | `/v1/boleto/webhook/payment` | Payment notification — re-confirms with provider before crediting | n/a        |

<details>
<summary><strong>POST /boletos: example</strong></summary>

**Request:**

```json
{
    "accountId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
    "payerName": "John Doe",
    "payerDocument": "12345678901",
    "amount": 500.0,
    "dueDate": "2024-12-31",
    "description": "Invoice #12345"
}
```

**Response `201 Created`:**

```json
{
    "id": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
    "providerChargeId": 12345678,
    "payerName": "John Doe",
    "payerDocument": "12345678901",
    "amount": 500.0,
    "dueDate": "2024-12-31",
    "description": "Invoice #12345",
    "barcode": "00000.00000 00000.000000 00000.000000 0 00000000000000",
    "billetLink": "https://boleto.example.com/12345678",
    "pdfUrl": "https://boleto.example.com/pdf/12345678",
    "status": "PENDING"
}
```

</details>

---

## Architecture Decision Records

### ADR-001: Transactional Outbox instead of direct event publishing

**Context.** Financial operations cannot lose events. Publishing to a broker after the commit creates a failure window: the database confirms, publishing fails, and the event is lost.

**Decision.** Events are written to `outbox_events` in the same transaction as the business operation. The `OutboxProcessor` periodically queries pending events, dispatches each one, and marks it as processed.

**Benefits**

- At-least-once delivery, resilient to JVM failures
- No distributed transactions or 2PC
- Consistent audit trail by construction

**Trade-offs**

- Additional latency of up to `interval-ms` (default 5s)
- Possible duplication: consumers must be idempotent
- Requires a cleanup routine for old records

---

### ADR-002: Database-based idempotency

**Context.** Clients resend requests after network timeouts. Without idempotency, a retry could credit a value twice.

**Decision.** Every mutating operation requires the `X-Idempotency-Key` header. The key, operation type, and serialized response are stored in `idempotency_keys` with a 24h TTL. Concurrent requests with the same key follow the claim-winner / await pattern.

**Benefits**

- Exactly-once effect within the TTL window
- Covers crash-after-commit and crash-before-reply scenarios
- Replays return the original response

**Trade-offs**

- Additional write per mutating request
- Concurrent losers wait for the winner, with possible `IdempotencyTimeoutException`
- Retries after the 24h window are treated as new operations

---

### ADR-003: Pessimistic locking for transfers, optimistic for other operations

**Context.** Concurrent transfers between the same account pair, in opposite directions, can cause deadlocks if locks are acquired in different orders.

**Decision.** `TransferService` acquires `PESSIMISTIC_WRITE` on both accounts, ordered by ascending UUID, before any validation or mutation. Deposits and withdrawals use optimistic locking via `@Version`, with up to 3 attempts on conflict.

**Benefits**

- Deadlock elimination by deterministic lock ordering
- Guarantee that balance does not change between read and write

**Trade-offs**

- Longer lock retention on transfers
- Possible serialization on accounts with high concurrent transfer volume

---

### ADR-004: WebClient for PSP integration

**Context.** The application is synchronous (Spring MVC), but calls to Efí Bank are I/O-bound and benefit from a modern HTTP client.

**Decision.** Use `WebClient` instead of `RestTemplate`, with explicit `.block()` calls at the MVC boundary.

**Benefits**

- Better connection management and timeout API (`Duration.ofSeconds(10)`)
- Open path to a reactive evolution

**Trade-offs**

- `.block()` is a bridge between models, not a reactive architecture
- At scale, requires adequate thread pool sizing

---

### ADR-005: Caffeine instead of Redis for OAuth tokens

**Context.** Efí Bank OAuth tokens expire in ~3600s and are obtained via client credentials with mTLS.

**Decision.** Cache access token in Caffeine, with TTL below real expiration and eviction on 401 PSP responses.

**Benefits**

- No additional operational component
- Token retrieval at sub-millisecond latency

**Trade-offs**

- Each instance maintains its own token
- Reactive renewal (cache miss or eviction on 401)

---

### ADR-006: MFA enforcement in JWT filter

**Context.** The `JwtAuthenticationFilter` validates JWTs but never checks the `requiresMfa` flag returned by `AuthenticationService`. Users with MFA enabled can access protected endpoints using only their password or leaked credentials, without completing the TOTP challenge. This makes MFA purely decorative and exposes financial accounts to unauthorized access.

**Decision.** After JWT validation in `JwtAuthenticationFilter`, if the user has `requiresMfa=true` and no completed MFA challenge marker exists in the security context, return HTTP 403 before establishing authentication. A new `MfaChallengeService` records a completed TOTP challenge (validated via `MfaService`) as a short-lived Redis-backed marker scoped to the user. Public routes (login, register, password reset) remain unaffected.

**Benefits**

- MFA enforced for all protected endpoints, closing security gap F01
- Centralized enforcement in a single filter, not scattered across controllers
- Public authentication routes remain accessible without MFA

**Trade-offs**

- Adds a filter-level check that must be maintained alongside security configuration
- Users with MFA enabled but no TOTP device are blocked until grace period or admin bypass is provided

---

### ADR-007: JWT blacklist fail-closed

**Context.** `TokenBlacklistService.isBlacklisted()` returns `false` when Redis is unavailable, allowing revoked tokens (logout, password change, fraud) to remain valid during Redis outages. This makes token revocation unreliable and exposes the system to unauthorized access after a token should have been revoked.

**Decision.** `TokenBlacklistService.isBlacklisted()` returns `true` (rejects) when Redis is unavailable, configured by `auth.redis.fail-open=false` in production. A critical log is emitted when Redis is down. The `blacklistToken` write also logs a warning when Redis is unavailable.

**Benefits**

- Revoked tokens are always rejected, even during Redis outages, closing security gap F03
- Security takes precedence over availability for revoked tokens
- Critical log alerts operators to Redis outages affecting security

**Trade-offs**

- During a Redis outage, ALL users are blocked from authentication, including legitimate users with valid non-revoked tokens
- Requires Redis monitoring and failover to minimize availability impact

---

### ADR-008: Configurable PIX webhook IPs + trusted proxy

**Context.** `PixWebhookController` compares `X-Forwarded-For` against the hardcoded constant `EFI_WEBHOOK_IP = "34.193.116.226"`. If Efí Bank changes its webhook delivery IP, all PIX webhook notifications are rejected with 403. Additionally, there is no webhook signature validation — only IP allowlisting, which is vulnerable to IP spoofing if `X-Forwarded-For` is trusted without a trusted-proxy check.

**Decision.** Replace hardcoded `EFI_WEBHOOK_IP` with `WEBHOOK_EFI_IPS` environment variable (comma-separated list). Validate `X-Forwarded-For` only when `remoteAddr` is in a configured trusted-proxy list (`auth.security.trusted-proxy-ips`). Webhook signature/certificate validation is enforced at the infrastructure layer (ALB/Nginx per Efí Bank documentation); the application logs a warning if no signature header is present.

**Benefits**

- Resilient to Efí Bank IP delivery changes (F04)
- Prevents `X-Forwarded-For` spoofing via trusted-proxy check (O05)
- Configuration-driven, no code change needed when IPs change

**Trade-offs**

- Webhook signature validation deferred to infrastructure layer; application only logs a warning if no signature is present
- Requires infrastructure team to configure ALB/Nginx for webhook signature validation

---

### ADR-009: PIX webhook batch partial-failure tolerance

**Context.** `PixWebhookController` returns HTTP 500 on the first failed payment in a batch, preventing remaining payments in the same batch from being processed. This can cause PIX payments to be left uncredited if Efí Bank does not retry the batch.

**Decision.** `PixWebhookController` iterates all payments in the batch independently, catching per-payment exceptions and continuing. It returns 200 if at least one payment was processed; failed payments are published to the Transactional Outbox for retry. Returns 500 only if the entire batch fails to parse.

**Benefits**

- Each payment is processed or retried; no lost credits (O02)
- Batch isolation: one failing payment does not block others

**Trade-offs**

- Returns 200 even when some payments failed (retry via outbox handles them)
- Slightly more complex controller logic

---

### ADR-010: Idempotency key completion in same transaction

**Context.** `IdempotencyService.completeKey()` and `markProcessed()` use `Propagation.REQUIRES_NEW`, committing the idempotency key independently of the business transaction. If the business transaction rolls back after the key is marked `COMPLETED`, the client receives an error but the key is already consumed — a safe retry is impossible.

**Decision.** Remove `Propagation.REQUIRES_NEW` from `completeKey` and `markProcessed`. Complete the key within the caller's transaction using `TransactionSynchronization.afterCommit`, so the key is only marked `COMPLETED` after the business transaction commits successfully.

**Benefits**

- Atomicity between business effect and idempotency record (O01)
- Safe retries: if business transaction rolls back, key completion is also rolled back

**Trade-offs**

- Idempotency key lock held for the duration of the business transaction
- Slightly longer lock contention on high-contention keys

---

### ADR-011: WebClient server certificate validation

**Context.** `EfiWebClientConfig.buildMtlsHttpClient()` configures only `keyManager` (client certificate) for mTLS to Efí Bank. It does not configure `trustManager`, so the Efí Bank server certificate is not explicitly validated. This is vulnerable to MITM attacks in corporate proxy/SSL inspection networks.

**Decision.** Configure `trustManager` in `SslContextBuilder` using the Efí Bank server certificate chain. Client certificate (PKCS#12) remains via `keyManager`.

**Benefits**

- Mutual TLS validates both client and server (O04)
- Protects against MITM in inspected networks

**Trade-offs**

- Requires managing Efí Bank server certificate truststore
- Certificate rotation requires truststore update

---

### ADR-012: Prod profile by default + ddl-auto=validate + circuit breaker active

**Context.** `application.properties` sets `spring.profiles.active=dev`, enabling DEBUG SQL logging, `show-sql=true`, and 100% tracing sampling. `hibernate.ddl-auto=update` can cause schema drift and data loss. Resilience4j circuit breaker is commented out.

**Decision.** `application.properties` sets `spring.profiles.active=prod`. `application-prod.properties` sets `spring.jpa.hibernate.ddl-auto=validate`, WARN/ERROR logging, `generate_statistics=false`, tracing sampling 0.10. Resilience4j circuit breaker is uncommented and tuned (sliding window 100, failure rate 50%, wait duration 30s).

**Benefits**

- Prevents accidental debug logging and schema drift in production (F02, F06)
- Circuit breaker protects against PSP failure cascades (O03)

**Trade-offs**

- Dev profile must be explicitly enabled for local development
- Circuit breaker thresholds require tuning in staging before production

---

### ADR-013: JWT keys to secrets management

**Context.** JWT RSA keys are stored in `data/keys/` (untracked, no rotation, no KMS). If the private key leaks, all JWTs are compromised.

**Decision.** Remove `data/keys/` from version control (gitignored). In production, JWT RSA keys are supplied via KMS/Vault/HSM referenced by `JWT_PRIVATE_KEY_PATH`/`JWT_PUBLIC_KEY_PATH`. As an interim step, keys are generated at startup if absent, stored with `chmod 600`, and rotation is triggered by a scheduled job with dual-parser window.

**Benefits**

- Limits blast radius of key compromise (F05)
- Key rotation reduces exposure window

**Trade-offs**

- Interim step still stores keys on disk (less secure than KMS)
- Requires operational procedures for key backup and rotation

---

### ADR-014: PixService TransactionTemplate standardization

**Context.** `PixService` uses `@Transactional` instead of `TransactionTemplate` (unlike `DepositService`, `TransferService`, `BoletoService`). An annotated TODO acknowledges this debt.

**Decision.** Refactor `PixService.executeCreateCharge` and `executeWebhookPayment` to use `TransactionTemplate` for atomicity between charge persistence, gateway call outcome, and idempotency completion.

**Benefits**

- Consistency with existing transaction pattern (D01)
- Atomicity between charge persistence and idempotency

**Trade-offs**

- Refactoring effort; risk of introducing transaction boundary bugs

---

### ADR-015: Standardized boleto fault codes

**Context.** `BoletoFaultCode` uses mixed `BANKING_BOLETO_00X` prefixes, inconsistent with the `BANKING_<DOM>_<SEQ>` pattern used by other domains.

**Decision.** Rename `BANKING_BOLETO_00X` prefixes to `BANKING_BOLETO_XXX` following the `BANKING_<DOM>_<SEQ>` pattern.

**Benefits**

- Uniform error contract across domains (D03)
- Consistent error handling and metrics

**Trade-offs**

- Breaking change for clients parsing boleto fault codes

---

### ADR-016: Application metrics and observability

**Context.** No application-level metrics exist for payment, auth, idempotency, or outbox flows. No baseline performance measurement exists.

**Decision.** Add Micrometer custom meters (counter, timer, histogram) for auth, payments, idempotency, and outbox flows. Expose via existing `/actuator/prometheus` (Micrometer Prometheus registry already in `pom.xml`).

**Benefits**

- Objective measurement of improvements (O09, G06)
- SLO validation during load tests
- Production observability

**Trade-offs**

- Additional metric cardinality to manage
- Dashboards/alerts deferred to infrastructure change

---

### ADR-017: Load testing with k6

**Context.** No load tests exist; only small concurrency tests (CountDownLatch, up to 12 threads). No defined performance SLOs or baseline.

**Decision.** Add k6 test scenarios for payment endpoints under high concurrency with defined SLOs (login p95 < 200ms, PIX charge p95 < 500ms, webhook p95 < 100ms, etc.). Run against Testcontainers + WireMock Efí sandbox.

**Benefits**

- Validates system under high concurrency before production (G06)
- Baseline and before/after metrics tracked in `docs/metrics.md`

**Trade-offs**

- k6 execution time added to CI
- SLO thresholds require calibration in staging

---

## Performance and operations

### Cache

| Cache             | Key            | TTL   | Eviction                        |
| ----------------- | -------------- | ----- | ------------------------------- |
| `efi-oauth-token` | `access_token` | 3000s | Manual on 401 response from PSP |
| `cnpj`            | CNPJ value     | 3000s | Manual                          |

### Critical indexes

| Index                              | Columns                                         | Type           | Purpose                                                  |
| ---------------------------------- | ----------------------------------------------- | -------------- | -------------------------------------------------------- |
| `idx_transactions_account_created` | `(account_id, created_at DESC)`                 | B-tree         | Transaction history and balance consistency verification |
| `idx_transactions_idempotency`     | `(idempotency_key, type)`                       | Unique         | Prevents duplicate transactions on concurrent retries    |
| `idx_pix_charges_expiration`       | `(expires_at) WHERE status = 'PENDING'`         | Partial        | Expiration job scans only pending charges                |
| `idx_pix_keys_active_value`        | `(value) WHERE status = 'ACTIVE'`               | Unique partial | Enforces BACEN active PIX key uniqueness rule            |
| `idx_outbox_status_created`        | `(status, created_at) WHERE status = 'PENDING'` | Partial        | Outbox processor queries only pending events             |

### Connection pool

HikariCP is configured with `maximum-pool-size=10` and `minimum-idle=2`, suitable for a single instance. In multi-instance deployments, sizing should consider the PostgreSQL `max_connections` limit and expected concurrent webhook volume.

### Scaling considerations

- **Outbox:** the processor runs on a single thread with a configurable interval; throughput scales with `interval-ms` and batch size tuning.
- **OAuth tokens:** kept per instance; in horizontal deployments, each instance obtains its own token.
- **Scheduled jobs:** multi-instance coordination already implemented via **ShedLock** (JDBC LockProvider, `shedlock` table) — only one instance runs each job at a time, with paginated processing where each item expires in its own `REQUIRES_NEW` transaction.
- **Security state in Redis:** rate limiting, JWT blacklist, and lockout share state via Redis (atomic Lua script), with configurable fail-open/fail-closed (`auth.redis.fail-open=false` by default).
- **PIX webhooks:** each notification is processed in an independent transaction, isolating failures between events in the same batch.

---

## Roadmap

### Front-end

A **web interface** for platform consumption is planned, covering:

- Account opening and management
- Statement and transaction history
- Deposits, withdrawals, and transfers
- PIX charge generation and tracking (QR Code and copy and paste)
- PIX key management
- Boleto issuance and query

The front-end will consume the REST API documented above, leveraging the OpenAPI contract already exposed via Swagger UI.

### Known limitations

| Item                                  | Description                                                                                                                                                                       |
| ------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Circuit breaker**                   | The Resilience4j circuit breaker is configured in `application-dev.properties`, but commented out. Requires threshold tuning before activation in production.                     |
| **Boleto fault code standardization** | `BoletoFaultCode.java` contains a TODO: boleto fault codes use mixed prefixes (`BANKING_BOLETO_00X`) inconsistent with the rest of the codebase.                                  |
| **Email notification**                | Email verification flow and resend cooldown implemented in the backend, but without email provider integration (SMTP/SES) — tokens are generated and persisted, delivery pending. |
| **JWT keys on disk**                  | RSA keys persisted in `data/keys` with restricted permissions; migration to Vault/KMS recommended before production.                                                              |

---

---
