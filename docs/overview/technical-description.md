# Technical description — banking-mvp

This is one of the most comprehensive documents in the repository. It describes the real banking-mvp implementation with technical precision: stack, architecture, modules, responsibilities, data and control flows, persistence, integrations, configuration, error handling, observability, testing, build, and limitations. Mermaid diagrams illustrate architecture and flows.

All referenced file paths, packages, classes, and components exist in the repository.

---

## 1. Technology stack and dependencies

The project is a **Spring Boot 4.0.3** application (parent `spring-boot-starter-parent`) compiled with **Java 21** (LTS), managed by **Maven** (`pom.xml`, wrapper `./mvnw`).

### Production dependencies (from `pom.xml`)

| Dependency                                                 | Purpose                                                                    |
| ---------------------------------------------------------- | -------------------------------------------------------------------------- |
| `spring-boot-starter-data-jpa`                             | Persistence ORM with Spring Data JPA + Hibernate                           |
| `spring-boot-starter-flyway`                               | Database schema versioning                                                 |
| `spring-boot-starter-webmvc`                               | Synchronous REST API (Spring MVC)                                          |
| `spring-boot-starter-webflux`                              | WebClient for reactive HTTP clients (PSPs)                                 |
| `datasource-micrometer-spring-boot`                        | JDBC connection observation via Micrometer                                 |
| `spring-boot-starter-validation`                           | Jakarta Validation of DTOs                                                 |
| `spring-boot-starter-security`                             | Spring Security (authentication/authorization)                             |
| `spring-boot-starter-data-redis`                           | Shared security state in Redis                                             |
| `spring-cloud-starter-circuitbreaker-reactor-resilience4j` | Circuit breaker for PSP calls                                              |
| `flyway-database-postgresql`                               | Flyway migration driver for PostgreSQL                                     |
| `springdoc-openapi-starter-webmvc-ui`                      | OpenAPI 3 / Swagger UI generated from code                                 |
| `spring-boot-docker-compose`                               | Docker Compose integration in dev                                          |
| `postgresql`                                               | PostgreSQL 17 JDBC driver                                                  |
| `commons-codec`                                            | Codec utilities (fixed version 1.19.0)                                     |
| `jjwt-api/impl/jackson` (0.12.6)                           | RS256 JWT creation and validation                                          |
| `shedlock-spring` + `shedlock-provider-jdbc-template`      | Distributed locking for schedulers (table `shedlock`)                      |
| `spring-boot-starter-cache` + `caffeine`                   | Local in-process cache (OAuth tokens, CNPJ)                                |
| `spring-retry` + `spring-aspects`                          | Programmatic retry (`RetryTemplate`, `@Retryable`)                         |
| `spring-boot-starter-opentelemetry`                        | Distributed tracing and metrics via Micrometer OTLP                        |
| `lombok` (optional)                                        | Constructor, getter, log generation (`@RequiredArgsConstructor`, `@Slf4j`) |

### Test dependencies (scope `test`)

| Dependency                                                   | Purpose                                    |
| ------------------------------------------------------------ | ------------------------------------------ |
| `spring-boot-starter-test`                                   | Spring Boot test support                   |
| `spring-boot-test-autoconfigure`                             | Test auto-configuration                    |
| `spring-boot-starter-data-jpa-test`                          | JPA repository slice tests                 |
| `spring-boot-starter-flyway-test`                            | Flyway migration tests                     |
| `spring-boot-starter-webflux-test`                           | WebFlux slice tests                        |
| `spring-boot-starter-webmvc-test`                            | Spring MVC slice tests                     |
| `spring-boot-testcontainers`                                 | Testcontainers for integration             |
| `testcontainers-junit-jupiter` + `testcontainers-postgresql` | Ephemeral PostgreSQL 17 containers         |
| `wiremock-standalone` (3.6.0)                                | External API simulation (Efí Bank sandbox) |
| `awaitility` (4.2.0)                                         | Asynchronous assertions with polling       |

### Build plugins

- `maven-compiler-plugin 3.14.1` with Lombok 1.18.42 annotation processor.
- `spring-boot-maven-plugin` (packages fat jar, excludes Lombok).

Database: **PostgreSQL 17**. Security state/cache: **Redis 7**. Observability: **Prometheus, Grafana, Jaeger** (via Docker Compose).

---

## 2. Architecture overview

banking-mvp is a **modular monolith**: a single deployment, organized into domain packages (`account`, `transaction`, `pix`, `boleto`, `auth`, `compliance`) and cross-cutting packages (`shared`). Each business module follows the **API → Service → Domain → Infrastructure** layering.

### High-level diagram (Mermaid)

```mermaid
flowchart TD
    subgraph API["API layer (Spring MVC)"]
        AC[AccountController]
        TC[TransactionController / TransactionHistoryController]
        PC[PixController / PixWebhookController]
        BC[BoletoController / BoletoWebhookController]
        AU[AuthController / ApiKeyController / JwksController]
    end

    subgraph SEG["Security (auth)"]
        JF[JwtAuthenticationFilter]
        AF[ApiKeyAuthenticationFilter]
        JWT[JwtService — RS256 + rotation]
        MFA[MfaService — TOTP RFC 6238]
        RT[RefreshTokenService]
        LOCK[LockoutService / RedisRateLimiter]
        ERR[SecurityErrorHandler]
    end

    subgraph SVC["Service layer"]
        AS[AccountService]
        DS[DepositService]
        WS[WithdrawalService]
        TS[TransferService]
        PS[PixService / PixKeyService]
        BS[BoletoService]
        IOE[IdempotentOperationExecutor]
        OP[OutboxProcessor]
    end

    subgraph DOM["Domain"]
        ACCT[Account]
        TXN[Transaction]
        PX[PixCharge / PixKey]
        BLT[Boleto]
        IX[IdempotencyKey]
        OX[OutboxEvent]
    end

    subgraph INFRA["Infrastructure"]
        GWP[EfiPixGateway mTLS]
        GWA[EfiPixAuthGateway — OAuth2 + Caffeine]
        GWE[EfiEvpGateway]
        GWB[EfiBoletoGateway mTLS]
        GWBR[BrasilApiComplianceGateway]
        JPA[(PostgreSQL 17 — Flyway)]
        CAF[(Caffeine)]
        RED[(Redis 7)]
        SCH[Schedulers + ShedLock]
        OBS[OpenTelemetry → Prometheus / Jaeger]
    end

    AU --> SEG
    AC --> AS --> ACCT
    TC --> DS & WS & TS --> TXN
    PC --> PS --> PX
    BC --> BS --> BLT
    DS & WS & TS --> IOE --> IX
    PS --> OP --> OX
    ACCT & TXN & PX & BLT & OX & IX --> JPA
    JWT & MFA & RT & LOCK --> RED
    GWP & GWB --> JPA
```

---

## 3. Modules and responsibilities

| Module        | Package                   | Responsibilities                                                                                                            |
| ------------- | ------------------------- | --------------------------------------------------------------------------------------------------------------------------- |
| `account`     | `.../banking/account`     | Account opening, query, blocking, unblocking, closing; document validation; account number generation; state transitions    |
| `transaction` | `.../banking/transaction` | Deposit, withdrawal, transfer; history; transaction auditing; audit listeners and retry                                     |
| `pix`         | `.../banking/pix`         | PIX charges, PIX keys, payment webhook, charge expiration, webhook registration, mTLS integration with Efí Bank             |
| `boleto`      | `.../banking/boleto`      | Boleto issuance, payment webhook, expiration scheduling, mTLS integration with Efí Bank                                     |
| `auth`        | `.../banking/auth`        | Registration, login, RS256 JWT + key rotation, JWKS, TOTP MFA, API Keys, RBAC, lockout, rate limiting, audit log            |
| `compliance`  | `.../banking/compliance`  | CPF/CNPJ validation via BrasilAPI                                                                                           |
| `shared`      | `.../banking/shared`      | Idempotency, outbox, global exceptions, observability (tracing/metrics), shared config, schedulers (ShedLock), shared audit |

### Dependency rules between modules

- Business modules depend on `shared` (idempotency, outbox, exceptions, observability, config).
- `auth` depends on `shared` and `compliance` (document validation on registration).
- `pix` and `boleto` depend on `shared` (outbox for event delivery, idempotency).
- `transaction` depends on `account` (account query/locking) and `shared`.
- No business module depends directly on another business module, except `transaction → account`.

---

## 4. Entry point and initialization

The entry point is:

`src/main/java/com/miqu3iasg/banking/BankingMvpApplication.java`

```java
@SpringBootApplication
@EnableJpaAuditing
@EnableCaching
@EnableScheduling
public class BankingMvpApplication {
    public static void main(String[] args) {
        SpringApplication.run(BankingMvpApplication.class, args);
    }
}
```

- `@SpringBootApplication`: auto-configuration, component scanning, bean configuration.
- `@EnableJpaAuditing`: activates auditing of `createdBy`, `updatedBy`, `created_at`, `updated_at` fields via `AuditableEntity`.
- `@EnableCaching`: enables Caffeine cache (`efi-oauth-token`, `cnpj`).
- `@EnableScheduling`: enables `@Scheduled` methods (outbox processor, boleto/PIX expiration, idempotency purge).

The application listens on port `8085` (`server.port=8085` in `application.properties`) and uses the `prod` profile by default (`spring.profiles.active=prod`).

---

## 5. Execution lifecycle

### HTTP request (typical mutating operation flow)

1. The client sends an HTTP request with `Authorization: Bearer <jwt>` or `Authorization: Bearer bk_<api-key>`, and, for mutating operations, the `X-Idempotency-Key` header.
2. `SecurityConfig` builds the filter chain: `ApiKeyAuthenticationFilter` and `JwtAuthenticationFilter` (before `UsernamePasswordAuthenticationFilter`). Session is `STATELESS`.
3. The controller (API layer) validates the request DTO with Jakarta Validation and delegates to the service.
4. The service runs within a transaction (`@Transactional` or `TransactionTemplate`):
    - Queries/updates domain entities via JPA repository.
    - For mutating operations, uses `IdempotentOperationExecutor` (key claim, action execution, key completion).
    - If it emits events, writes to `outbox_events` in the same transaction.
5. The controller returns the response (usually `201 Created` with `Location` header).
6. The `OutboxProcessor` (scheduled, default interval 5s) queries pending events, dispatches each one, and marks it as processed.

### Schedulers (ShedLock)

- Outbox processor: processes pending events every 5s.
- Boleto expiration: daily at 02:00 UTC.
- PIX charge expiration: daily at 02:00 UTC.
- Idempotency purge: daily at midnight (24h TTL).

All use `ShedLock` (JDBC LockProvider, `shedlock` table) to ensure only one instance runs each scheduled job at a time, in multi-instance deployments, with paginated processing where each item is processed in its own transaction where needed.

---

## 6. Data structures and main models

All entities extend `AuditableEntity` (`createdBy`, `updatedBy`, `created_at`, `updated_at`) and use `@Version` for optimistic locking.

### account

- `Account`: id (UUID), account_number (char8, UK), type, status, balance (`Money`: numeric19_4 + currency), holder_name, document_number, email, created_by, updated_by, version.
- `AccountStatus`: ACTIVE, BLOCKED, CLOSED.
- `AccountType`: CHECKING, SAVINGS.
- `AccountAction`: status transition actions (block, unblock, close).

### transaction

- `Transaction`: id, account_id (FK), counterpart_account_id (FK, nullable), type, status, amount, currency_code, description, reference_id, idempotency_key, version.
- `TransactionType`: DEBIT, CREDIT, TRANSFER_DEBIT, TRANSFER_CREDIT.
- `TransactionStatus`: PENDING, COMPLETED, FAILED, etc.

### pix

- `PixCharge`: id, txid (varchar35, UK), account_id (FK), amount, payer_name, payer_cpf_cnpj, qr_code, copy_paste, status, expires_at, paid_at, version.
- `PixChargeStatus`: PENDING, PAID, EXPIRED, CANCELLED.
- `PixKey`: id, account_id (FK), type, value (varchar77), status, version.
- `PixKeyType`: CPF, CNPJ, EMAIL, PHONE, RANDOM.
- `PixKeyStatus`: ACTIVE, INACTIVE.

### boleto

- `Boleto`: id, account_id (FK), payer_name, payer_document, amount, due_date, description, provider_charge_id (UK), barcode, billet_link, pdf_url, status, paid_at, version.
- `BoletoStatus`: PENDING, PAID, EXPIRED, CANCELLED.

### Idempotency and outbox (shared)

- `IdempotencyKey`: idempotency_key (varchar100, PK), response_body (text), status, operation_type, created_at, expires_at (24h TTL).
- `OutboxEvent`: id (UUID), event_type, aggregate_id, payload (JSONB), status, attempts, last_attempt_at, next_attempt_at, processed_at, created_at.
- `OutboxStatus`: PENDING, PROCESSED, FAILED.

### auth (summary)

- `User`, `Role`/`RoleEntity`, `RefreshToken`, `ApiKey`, `AuditLog`, `EmailVerificationToken`, `PasswordResetToken`, `MfaBackupCode`, `LoginAttempt`, `PasswordHistory`.

### Critical indexes (documented in the README)

| Index                              | Columns                                         | Type           | Purpose                                      |
| ---------------------------------- | ----------------------------------------------- | -------------- | -------------------------------------------- |
| `idx_transactions_account_created` | `(account_id, created_at DESC)`                 | B-tree         | Statement and balance consistency            |
| `idx_transactions_idempotency`     | `(idempotency_key, type)`                       | Unique         | Prevents duplicate transactions on retries   |
| `idx_pix_charges_expiration`       | `(expires_at) WHERE status = 'PENDING'`         | Partial        | Expiration job scans only pending charges    |
| `idx_pix_keys_active_value`        | `(value) WHERE status = 'ACTIVE'`               | Unique partial | Enforces BACEN active PIX key uniqueness     |
| `idx_outbox_status_created`        | `(status, created_at) WHERE status = 'PENDING'` | Partial        | Outbox processor queries only pending events |

---

## 7. Data and control flows

### Deposit (idempotent)

```text
Client → TransactionController → IdempotentOperationExecutor
                                        → claimKey (INSERT ... ON CONFLICT DO NOTHING)
                                        → hit? return stored response
                                        → DepositService.deposit
                                            → AccountRepository.findById + @Version (optimistic lock)
                                            → Account.credit(amount)
                                            → TransactionRepository.save
                                            → completeKey (within the same transaction, ADR-010)
                                            → TransactionResponse
```

Concurrency: two deposits on the same account → `@Version` rejects one; `depositLockRetryTemplate` re-executes with exponential backoff + jitter (up to 3 attempts).

### Transfer (ordered pessimistic locking)

```text
TransferService:
  1. Query origin and destination accounts by ID
  2. Order UUIDs ascending (min → max)
  3. Acquire PESSIMISTIC_WRITE on account A (min UUID)
  4. Acquire PESSIMISTIC_WRITE on account B (max UUID)
  5. Validate ACTIVE status on both
  6. Verify origin balance >= amount
  7. Debit origin, credit destination
  8. Persist both Transactions in the same DB transaction
  9. COMMIT
```

UUID ordering eliminates deadlocks between concurrent transfers on the same account pair (ADR-003).

### PIX webhook

```text
Efí Bank → PixWebhookController
  → Verify IP allowlist (WebhookIpAllowlist, trusted-proxy)
  → not authorized: 403 Forbidden
  → authorized: PixService.processWebhookPayment
      → PixChargeRepository.findByTxid
      → charge.markAsPaid(timestamp)
      → credit account balance (atomic)
      → 200 OK
```

Each notification is processed in an independent transaction, isolating failures between events in a batch (ADR-009).

---

## 8. Persistence and storage

- **PostgreSQL 17** is the main relational database.
- **Flyway** is the sole schema owner. In production `spring.jpa.hibernate.ddl-auto=validate`; Hibernate never alters the schema. Schema changes require an explicit Flyway migration.
- Data stored: accounts, transactions, PIX charges, PIX keys, boletos, users, roles, refresh tokens, API keys, audit log, idempotency keys, outbox events, shedlock.
- **Redis 7**: JWT blacklist, rate limiting, lockout, TOTP replay, shared security state.
- **Caffeine (local)**: Efí Bank OAuth tokens (TTL 3000s, eviction on 401) and CNPJ lookups (TTL 3000s).
- No message broker; the transactional outbox replaces Kafka/RabbitMQ with eventual delivery (5s polling).

---

## 9. Configuration

### Spring profiles

| Profile            | Use                     | Key characteristics                                                                 |
| ------------------ | ----------------------- | ----------------------------------------------------------------------------------- |
| `prod`             | Production (default)    | `ddl-auto=validate`, WARN/ERROR logs, circuit breaker active, tracing sampling 0.10 |
| `dev`              | Local development       | `ddl-auto=update`, DEBUG logs, show-sql, tracing sampling 1.0                       |
| `integration-test` | Integration tests       | Testcontainers PostgreSQL 17 + Redis 7, `ddl-auto=create-drop`, outbox disabled     |
| `e2e-test`         | E2E against Efí sandbox | Requires real credentials                                                           |
| `auth-test`        | Auth tests              | Auth-specific configuration                                                         |

### Configuration files

- `src/main/resources/application.properties`: port 8085, application name, `prod` profile, OpenTelemetry sampling 0.10, env prod.
- `src/main/resources/application-dev.properties`: datasource, JPA debug, cache, Efi/boleto properties, resilience4j retry, scheduling, BrasilAPI.
- `src/main/resources/application-prod.properties`: `ddl-auto=validate`, WARN logs, circuit breaker (sliding window 100, failure rate 50%, wait 30s), Redis fail-closed, HikariCP `maximum-pool-size=20`.
- `src/main/resources/auth.properties`: auth properties.
- Environment variables: `POSTGRES_*`, `EFI_*`, `JWT_*`, `AUTH_ENCRYPTION_KEY`, `MANAGEMENT_USER/PASSWORD`, `BRASIL_API_*`.

### Connection pool (HikariCP)

Production: `maximum-pool-size=20`, `minimum-idle=5`, `connection-timeout=30000`, `idle-timeout=600000`. Dev: `minimum-idle=2`.

---

## 10. Error handling and logging

- `BusinessException` is the base business exception. Each domain defines specific exceptions (`AccountNotFoundException`, `InsufficientFundsException`, `PixKeyNotFoundException`, `BoletoNotFoundException`, etc.).
- `FaultCode` and subclasses (`AuthFaultCode`, `PixFaultCode`, `BoletoFaultCode`, `TransactionFaultCode`, `AccountFaultCode`, `CustomerFaultCode`, `ComplianceFaultCode`) standardize codes in the format `BANKING_<DOM>_<SEQ>`.
- `GlobalExceptionHandler` catches exceptions and maps them to `ErrorResponse` (HTTP status, code, message).
- Unexpected exceptions cause transaction rollback (`@Transactional` rolls back by default on `RuntimeException`).
- Logs via SLF4J (`@Slf4j` via Lombok). In production, root level `WARN` and application package `WARN`; do not log sensitive data (CPF, password, API key).

---

## 11. Security

- Stateless API (`SessionCreationPolicy.STATELESS`), CSRF disabled.
- Authentication via JWT (Bearer) or API Key (`bk_` prefix).
- JWT RS256 signed with private key, verified via JWKS (`/.well-known/jwks.json`). Key rotation with dual-parser window.
- JWT blacklist fail-closed (`auth.redis.fail-open=false`): revoked tokens rejected even during Redis unavailability.
- MFA TOTP (RFC 6238), secret encrypted with AES-256-GCM, replay protection per slot in Redis, constant-time comparison.
- Rate limiting and lockout via Redis (atomic Lua script).
- PIX/boleto webhooks protected by IP allowlist + trusted-proxy check.
- mTLS to Efí Bank: client certificate PKCS#12 (`keyManager`) + server certificate validation (`trustManager`, ADR-011).
- Security headers: HSTS, CSP, X-Content-Type-Options, Referrer Policy, Permissions Policy, frame-options deny.
- Management endpoints (`/actuator/**`) require role `ACTUATOR_ADMIN`.
- Do not commit secrets (`data/`, `certs/`, `.env` in `.gitignore`).

---

## 12. Observability

- **Micrometer + OpenTelemetry**: metrics and distributed tracing (OTLP).
- **Actuator**: `/actuator/health`, `/actuator/metrics`, `/actuator/prometheus`, `/actuator/info`.
- **Prometheus**: metrics collection (port 9090).
- **Grafana**: dashboards (port 3000).
- **Jaeger**: distributed tracing (port 16686, OTLP 4318).
- Custom metrics per domain: `AuthMetrics`, `PixMetrics`, `BoletoMetrics`, `TransactionMetrics`, `AccountMetrics`, `IdempotencyMetrics`, `ErrorMetrics`, `RetryMetrics`, `EventListenerMetrics`.
- Tracing: `TracingAttributes` for log ↔ trace correlation (trace_id, span_id in audit log).
- Sampling: 0.10 in production, 1.0 in dev.

---

## 13. Testing and quality

- **JUnit 5** as main framework.
- **Testcontainers**: ephemeral PostgreSQL 17 and Redis 7 for integration tests.
- **WireMock**: external API simulation (Efí Bank sandbox) for E2E tests.
- **Awaitility**: asynchronous assertions.
- `AbstractIntegrationTestSupport`: base class for integration tests (Testcontainers, `integration-test` profile, concurrency utilities `runConcurrent`/`runConcurrentTimed`, up to 12 threads, 30s timeout).
- Custom architecture tests: `NoSystemUserIdInProductionTest`, `ServiceRequiresUserIdArchitectureTest`.
- **Integration and E2E tests require `EFI_TRUSTSTORE_PATH` and `EFI_TRUSTSTORE_PASSWORD` JVM system properties** for mTLS server certificate validation via `EfiWebClientConfig.buildTrustManagerFactory()`. Integration tests use `src/test/resources/test-cert.p12`; E2E tests use JDK cacerts.
- CI (`.github/workflows/ci.yml`): `./mvnw test` (JDK 21), `dev-profile-guard`, Trivy vulnerability scan (CRITICAL/HIGH), Docker image build and push to GHCR.
- No formal minimum coverage; expectation: idempotency and transaction tests for mutating features, regression tests for bugs, concurrency scenarios for critical layers.
- No `Thread.sleep` in tests; use Awaitility.

### CI vs local test scope

The complete local test suite includes **all** applicable test categories:

| Test category | Executed locally? | Executed in CI? | Reason for CI exclusion |
|---------------|-------------------|-----------------|-------------------------|
| Unit tests | Yes | Yes | — |
| Integration tests (Testcontainers) | Yes | Yes | — |
| Architecture tests | Yes | Yes | — |
| E2E tests (Efí Bank sandbox) | Yes | **No** | Requires real Efí Bank sandbox credentials and network access |
| k6 load / stress / performance | Yes | **No** | Requires k6 binary and a running application endpoint |

E2E tests and k6 load tests must remain executable locally even though excluded from CI.

---

## 14. Build and deployment

- Build: `./mvnw compile` / `./mvnw package -DskipTests`.
- Integration tests: `./mvnw test -Dspring.profiles.active=integration-test` with `-DEFI_TRUSTSTORE_PATH=src/test/resources/test-cert.p12 -DEFI_TRUSTSTORE_PASSWORD=changeit`.
- E2E: `./mvnw test -Dspring.profiles.active=e2e-test` (real credentials; use JDK cacerts as `EFI_TRUSTSTORE_PATH`).
- Docker: multi-stage Dockerfile (build with Temurin 21 JDK, run with Temurin 21 JRE, non-root `banking` user, port 8085, `prod` profile).
- CI builds and pushes to `ghcr.io/${{ github.repository }}` with SHA and ref tags; staging deploy (only `main`, `staging` environment).
- `docker compose up -d` starts local infrastructure (PostgreSQL 17, Redis 7, Prometheus, Grafana, Jaeger).

---

## 15. Architectural limitations and identified technical debt

- **No message broker**; outbox uses polling (throughput limited by processor polling).
- **Circuit breaker** configured in `application-dev.properties` but commented out; requires tuning before production.
- **Boleto fault codes** use mixed prefixes (`BANKING_BOLETO_00X`), inconsistent with `BANKING_<DOM>_<SEQ>` pattern (ADR-015, pending application).
- **Email notification** implemented in backend (tokens generated and persisted) but without real SMTP/SES integration.
- **JWT keys on disk** (`data/keys`, gitignored); migration to Vault/KMS recommended for production (ADR-013).
- **PixService** used `@Transactional` instead of `TransactionTemplate` (pending standardization, ADR-014).
- **PIX webhook** returns 200 even when some payments in a batch fail (retry via outbox, ADR-009).
- **PIX webhook IP** now configurable via environment variable (ADR-008); signature validation deferred to infrastructure layer.
- No web front-end; only REST API.
- PostgreSQL 17 single instance (high availability planned).

---

## 16. Cross-references

- `README.md`: overview, flows, data model, API, summarized ADRs (ADR-001 to ADR-017).
- `docs/overview/general-description.md`: conceptual and functional description.
- `GLOSSARY.md`: shared vocabulary.
- `docs/guides/`: commit, PR, documentation, testing, and coding guidelines.
- `AGENTS.md` / `CLAUDE.md`: AI agent instructions.
- `docs/runbook.md`: operational procedures and incident response.
- `.github/workflows/ci.yml`: CI/CD.
