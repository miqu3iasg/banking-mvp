# Glossary — banking-mvp

Shared vocabulary of the **banking-mvp** project. Use these terms in issues, PRs, ADRs, documentation, and code. Each entry has a concise and unambiguous definition.

Terms are organized by category. Within each category, entries are in alphabetical order.

---

## Banking domain

**Account:**
Entity representing a bank account of a holder. It has a number, type (checking or savings), status, balance, currency (BRL), holder name, document, email, and audit data (created by/updated by).

**Balance:**
Available value in the account, expressed as `Money` (amount + currency). Updated by deposits, withdrawals, and transfers.

**Transaction:**
Record of a financial movement in an account. It has type (deposit, withdrawal, transfer debit, transfer credit), status, amount, currency, origin account, counterpart account, and idempotency key.

**Deposit:**
Operation that credits funds into an account. It is idempotent by `X-Idempotency-Key`.

**Withdrawal:**
Operation that debits funds from an account. It is idempotent by `X-Idempotency-Key`.

**Transfer:**
Operation that moves funds from an origin account to a destination account. Uses ordered pessimistic locking by UUID to avoid deadlocks.

**PIX charge (PixCharge):**
PIX charge created locally with status `PENDING` before the call to Efí Bank. It has `txid`, QR Code, copy and paste, amount, payer, expiration date, and status.

**PIX key (PixKey):**
Key registered by an account to receive PIX transfers. It has type (CPF, CNPJ, email, phone, random), value, and status.

**Boleto:**
Collection title issued via Efí Bank. It has barcode, boleto link, PDF, due date, payer, amount, and status.

**Statement:**
History of transactions of an account, ordered by creation date.

---

## Identity and security

**User:**
Person who registers on the platform. Has email, hashed password, status, MFA enabled, and audit data.

**Role:**
Set of permissions associated with a user. Example: `ACTUATOR_ADMIN` for management endpoints.

**Access token (JWT):**
Token signed with RS256 (private key) that authenticates the user in requests. Verified via the public key exposed in JWKS.

**JWKS (JSON Web Key Set):**
Endpoint `/.well-known/jwks.json` that exposes the public key for JWT signature verification.

**JWT key rotation:**
Process of generating a new RSA key pair, keeping the previous key valid for a window (dual-parser) so already-issued tokens are not invalidated.

**MFA (Multi-Factor Authentication):**
Multi-factor authentication based on TOTP (RFC 6238). The secret is encrypted with AES-256-GCM. Replay protection per slot in Redis and constant-time comparison.

**Refresh token:**
Long-lived token used to obtain new access tokens. Supports family rotation (reuse revokes the whole family) and token theft detection.

**API Key:**
API key in the format `bk_` + 32 bytes base64url, associated with a user, with scopes, allowed IPs, and expiration date. The value is displayed only once at creation.

**JWT blacklist:**
List of revoked tokens (logout, password change, fraud) stored in Redis. Fail-closed behavior by default: if Redis is unavailable, revoked tokens are rejected.

**Account lockout:**
Account blocked after failed login attempts. Prevents authentication until unlocked.

**Rate limiting:**
Request rate limiting per client/IP, implemented with an atomic Lua script in Redis.

**Audit log:**
Record of relevant events (account creation, transfer, login, password change) with event type, user, hashed IP, hashed email, trace ID, span ID, and JSONB details.

**Fault code:**
Standardized error code in the pattern `BANKING_<DOM>_<SEQ>`, used to classify business errors and generate consistent metrics.

---

## Transactions and reliability

**Idempotency:**
Guarantee that a mutating operation executed multiple times with the same `X-Idempotency-Key` produces the effect only once. Implemented with `INSERT ... ON CONFLICT DO NOTHING` on the `idempotency_keys` table (24h TTL) and claim-winner / await pattern.

**Idempotency key:**
Identifier sent in the `X-Idempotency-Key` header that links repeated attempts of the same mutating operation.

**Transactional Outbox:**
Pattern in which outgoing events are written to the `outbox_events` table in the same transaction as the business operation. The `OutboxProcessor` periodically queries pending events, dispatches each one, and marks it as processed. Guarantees at-least-once delivery without distributed transactions.

**Outbox event:**
Record in `outbox_events` with event type, aggregate ID, payload (JSONB), status, attempts, and timestamps.

**Pessimistic lock:**
`PESSIMISTIC_WRITE` lock (`SELECT FOR UPDATE`) acquired on both accounts of a transfer, ordered by ascending UUID, to avoid deadlocks.

**Optimistic lock:**
Concurrency control via `@Version` column on entities. Used in deposits and withdrawals, with up to 3 attempts on conflict.

**ShedLock:**
Distributed locking mechanism (JDBC LockProvider, `shedlock` table) that ensures only one instance runs each scheduled job at a time, in multi-instance deployments, with paginated processing and `REQUIRES_NEW` per item.

**Outbox Processor:**
Scheduled component that queries pending events from `outbox_events`, dispatches them, and marks them as processed. Configurable interval (default 5s).

---

## External integrations

**Efí Bank (PSP):**
Payment service provider offering PIX and boleto APIs. Integration via WebClient with mTLS (client certificate PKCS#12) and server certificate validation.

**mTLS (Mutual TLS):**
Mutual TLS in which both client and server authenticate with certificates. Used for calls to Efí Bank.

**BrasilAPI:**
Public API for CPF/CNPJ validation and lookup, used by the compliance module.

**Webhook:**
Endpoint that receives external notifications (PIX payment confirmed, boleto payment confirmed). Protected by IP allowlist and trusted-proxy check.

**txid:**
PIX transaction identifier (35 characters), unique per charge.

**QR Code / copy and paste:**
Visual representation and text of the PIX code for paying a charge.

---

## Technology and infrastructure

**Spring Boot 4:**
Application framework. Version 4.0.3, with Java 21.

**Spring MVC:**
Synchronous REST API layer. Controllers expose HTTP endpoints.

**WebClient:**
Reactive Spring HTTP client, used for calls to Efí Bank and BrasilAPI, with mTLS support.

**Spring Data JPA + Hibernate:**
Persistence ORM layer. Maps domain entities to PostgreSQL tables.

**Flyway:**
Database schema versioning tool. It is the sole schema owner in production (`ddl-auto=validate`).

**PostgreSQL 17:**
Main relational database. ACID guarantees, JSONB, partial indexes, and CHECK constraints for financial invariants.

**Redis 7:**
In-memory store for shared security state: JWT blacklist, rate limiting, lockout, TOTP replay.

**Caffeine:**
Low-latency in-process local cache. Used for Efí Bank OAuth tokens and CNPJ lookups.

**HikariCP:**
Spring Boot default JDBC connection pool. Configured with `maximum-pool-size=20` in production.

**Resilience4j:**
Resilience library (retry with exponential backoff + jitter, circuit breaker) for PSP calls.

**Spring Retry:**
Programmatic retry support via `RetryTemplate`.

**Micrometer + OpenTelemetry:**
Metrics instrumentation and distributed tracing (OTLP). Exports to Prometheus and Jaeger.

**Actuator:**
Management endpoints of the application (`/actuator/health`, `/actuator/prometheus`, `/actuator/info`).

**Prometheus / Grafana / Jaeger:**
Observability stack: metrics collection, dashboards, and distributed tracing.

**Docker / Docker Compose:**
Local development infrastructure (PostgreSQL 17, Redis 7, Prometheus, Grafana, Jaeger).

**Testcontainers:**
Ephemeral PostgreSQL 17 and Redis containers for integration tests.

**WireMock:**
External API simulator (Efí Bank sandbox) for E2E tests without real credentials.

**Awaitility:**
Test library for asynchronous assertions with polling.

**JUnit 5:**
Main test framework.

**Lombok:**
Library that generates constructors, getters, and logs (`@RequiredArgsConstructor`, `@Slf4j`, `@Data`).

**Jakarta Validation:**
Request DTO validation with annotations (`@NotNull`, `@Email`, etc.).

---

## Process and artifacts

**ADR (Architecture Decision Record):**
Record of an architecture decision, its considered alternatives, and consequences. banking-mvp ADRs are documented in the `README.md` (ADR-001 to ADR-017).

**Conventional Commits:**
Commit message specification in the format `<type>(<scope>): <subject>`. See [`docs/guides/commit-guidelines.md`](./docs/guides/commit-guidelines.md).

**Spring profile:**
Set of configurations activated together. Profiles: `dev` (development), `prod` (production, default), `integration-test`, `e2e-test`, `auth-test`.

**Modular monolith:**
Architectural style in which the application is a single deployment, organized into domain modules (`account`, `transaction`, `pix`, `boleto`, `auth`, `compliance`, `shared`).

**API layer:**
Spring MVC controllers that receive HTTP requests and delegate to services.

**Service layer:**
`@Transactional` services that orchestrate business rules between domain and infrastructure.

**Domain layer:**
Entities and value objects that encapsulate business rules (e.g. `Account`, `Transaction`, `PixCharge`, `Boleto`, `User`).

**Infrastructure layer:**
JPA repositories, external integration gateways, configurations, and adapters.

**DTO (Data Transfer Object):**
Object used to transfer data between layers and in the API (request/response). Implemented as `record`s.

**Entity:**
Object persisted in the database, mapped by JPA/Hibernate.

**Value object:**
Immutable object describing a concept without its own identity (e.g. `Money`).

**Production environment (profile `prod`):**
Default active profile. `ddl-auto=validate`, WARN/ERROR logs, circuit breaker active, tracing sampling 0.10.

**Development environment (profile `dev`):**
Profile for local development. `ddl-auto=update`, DEBUG logs, show-sql, tracing sampling 1.0. Do not use in production.

**Secret:**
Sensitive credential or key (JWT private key, PKCS#12 certificate, database password). Never versioned; stored in environment variables / secrets manager.

**Payload:**
Content of a request or response, typically JSON.

**Idempotency-Key header:**
HTTP header `X-Idempotency-Key` required on mutating endpoints.

**Trace ID / Span ID:**
Distributed tracing identifiers propagated between services and recorded in the audit log.

**Health check:**
Endpoint `/actuator/health` that reports application and dependency status (database, Redis).

**mTLS certificate path / password:**
Path and password of the PKCS#12 certificate used to authenticate the client to Efí Bank.

**CORS:**
Cross-Origin Resource Sharing, configured in `SecurityConfig` with allowed origins.

**CSRF:**
Cross-Site Request Forgery. Disabled because the API is stateless (JWT) and the `Authorization` header prevents simple HTML form requests.

**HATEOAS / Location header:**
`Location` header returned in `201 Created` responses pointing to the created resource.

---

## Acronyms and abbreviations

| Acronym | Meaning |
|---|---|
| API | Application Programming Interface |
| CI | Continuous Integration |
| CPF | Cadastro de Pessoas Físicas (Brazilian individual taxpayer registry) |
| CNPJ | Cadastro Nacional de Pessoas Jurídicas (Brazilian corporate taxpayer registry) |
| DTO | Data Transfer Object |
| GDPR/LGPD | General Data Protection Law (Brazilian) |
| JWT | JSON Web Token |
| JWKS | JSON Web Key Set |
| MFA | Multi-Factor Authentication |
| MTLS | Mutual TLS |
| ORM | Object-Relational Mapping |
| PIX | Instant payment system of the Central Bank of Brazil |
| PSP | Payment Service Provider (payment provider, e.g. Efí Bank) |
| RBAC | Role-Based Access Control |
| TOTP | Time-based One-Time Password (RFC 6238) |
| TTL | Time-To-Live |
| UUID | Universally Unique Identifier |

---

## Project naming conventions

- **Java packages:** `com.miqu3iasg.banking.<module>.<layer>` (e.g. `com.miqu3iasg.banking.account.service`).
- **Entity classes:** domain name (`Account`, `Transaction`, `PixCharge`, `PixKey`, `Boleto`, `User`, `Role`).
- **Service classes:** `Service` suffix (`AccountService`, `PixService`, `TransferService`, `DepositService`, `WithdrawalService`, `BoletoService`).
- **API controllers:** `Controller` suffix (`AccountController`, `PixController`, `AuthController`, `TransactionController`).
- **Repositories:** `Repository` suffix (`AccountRepository`, `TransactionRepository`, `PixChargeRepository`, `UserRepository`).
- **Exceptions:** `Exception` suffix (`AccountNotFoundException`, `InsufficientFundsException`, `BusinessException`).
- **Fault codes:** pattern `BANKING_<DOM>_<SEQ>` (`BANKING_ACCOUNT_001`, `BANKING_TXN_002`, etc.).
- **DTOs:** descriptive names with `Request` / `Response` suffix (`CreateAccountRequest`, `AccountResponse`).
- **Cache keys:** `efi-oauth-token`, `cnpj`.
- **Table names:** lowercase, plural (`accounts`, `transactions`, `pix_charges`, `pix_keys`, `boletos`, `idempotency_keys`, `outbox_events`, `users`, `roles`, `api_keys`, `audit_log`, `shedlock`).

> **Known pitfall:** there are two packages with `AccountStatus` — `com.miqu3iasg.banking.auth.domain.AccountStatus` and `com.miqu3iasg.banking.account.domain.AccountStatus` — always use the full package name to avoid ambiguity.

---

## Relationships between concepts

- A **User** has zero or more **Accounts**.
- An **Account** has zero or more **Transactions** (as origin and/or counterpart).
- An **Account** has zero or more **PIX charges** and **PIX keys**.
- An **Account** has zero or more **Boletos**.
- A **Transaction** is identified by an **Idempotency Key**.
- A **PIX charge** generates zero or more **Outbox events**.
- A **User** has zero or more **Refresh tokens**, **API Keys**, **Audit records**, and **MFA backup codes**.
