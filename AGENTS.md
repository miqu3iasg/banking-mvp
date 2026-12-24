# AGENTS.md

Instructions for AI coding agents working on the **banking-mvp** repository. Humans should read the documents listed below; this file is the condensed, enforceable version.

This repository uses **English** as the documentation language.

---

## 1. What is banking-mvp

**banking-mvp** is a Brazilian banking platform built with **Spring Boot 4 (Java 21)**, with instant **PIX** payments and **boleto bancário** integrated with the **Efí Bank** API. The project is built around transactional consistency, idempotency, and reliable event delivery, and includes a complete **identity and security** module (RS256 JWT with key rotation, TOTP MFA, API Keys, RBAC, and auditing).

It is a **modular monolith**: business modules (`account`, `transaction`, `pix`, `boleto`) are supported by cross-cutting modules (`auth`, `compliance`, `shared`).

---

## 2. Read before changing anything

| Document                               | Language | Use for                                                       |
| -------------------------------------- | -------- | ------------------------------------------------------------- |
| [`README.md`](./README.md)             | en       | Overview, flows, data model, API, summarized ADRs, operations |
| [`docs/overview/`](./docs/overview)    | en       | General description and detailed technical description        |
| [`docs/adr/`](./docs/adr)              | en       | Architecture decisions and rejected alternatives              |
| [`docs/guides/`](./docs/guides)        | en       | Commits, PRs, documentation, tests, and coding guidelines     |
| [`GLOSSARY.md`](./GLOSSARY.md)         | en       | Shared vocabulary                                             |
| [`CONTRIBUTING.md`](./CONTRIBUTING.md) | en       | How to contribute                                             |
| [`AGENTS.md`](./AGENTS.md)             | en       | Non-negotiable rules for agents                               |

---

## 3. Non-negotiable rules

These are rules that, if broken, silently destroy the project's value. Never trade them for convenience.

1. **English only.** All production code — identifiers, comments, JavaDocs, commit messages, and ADRs — must be written in English. No Portuguese, no mixed languages.
2. **TDD first, build later.** No production code is written before a failing test exists. Every new feature starts with an intentional test that verifies something breakable or little-known.
3. **JavaDocs on everything.** Every class, every method, and every non-obvious decision or behavior (hidden flows, hidden dependencies) must be documented via JavaDocs.
4. **Idempotency on every mutating operation.** Every state-changing endpoint requires the `X-Idempotency-Key` header. The claim is done via `INSERT ... ON CONFLICT DO NOTHING` on the `idempotency_keys` table (24h TTL). Never remove or bypass `IdempotentOperationExecutor`.
5. **Transactional Outbox.** Events are written to the `outbox_events` table in the same transaction as the business operation. The `OutboxProcessor` dispatches pending events. Never publish events outside the DB transaction.
6. **Transfers use ordered pessimistic locking.** `TransferService` acquires `PESSIMISTIC_WRITE` on both accounts, ordered by ascending UUID, before any validation or mutation. Never change the lock acquisition order.
7. **Deposits and withdrawals use optimistic locking (`@Version`)**, with up to 3 attempts on conflict (dedicated `RetryTemplate`).
8. **Production profile by default.** `application.properties` sets `spring.profiles.active=prod`; `application-prod.properties` sets `hibernate.ddl-auto=validate`. Never switch to `update` or enable the `dev` profile in production (CI has a `dev-profile-guard` that blocks the build).
9. **JWT blacklist fail-closed.** `auth.redis.fail-open=false`: if Redis is unavailable, revoked tokens are rejected. Never switch to fail-open without an architecture decision.
10. **Do not commit secrets.** `data/`, `certs/` and `.env` are in `.gitignore`. Never add keys, certificates, or credentials to the repository.
11. **Do not fabricate evidence.** Do not report metrics, test counts, or load times that do not come from a real execution you can show.
12. **Commit discipline.** Maximum one commit per file for a single logical change. Prefer committing hunks (`git add -p`) to keep the git tree detailed. Every commit uses Conventional Commits with a body describing what was done and why.

---

## 4. Architecture in brief

```text
Client --HTTP (JWT / API Key)--> [Spring MVC Controllers]
                                          |
      +-----------------+-----------------+-----------------+
      |                 |                 |                 |
   account           transaction         pix             boleto
      |                 |                 |                 |
   AccountService  Deposit/Withdrawal  PixService      BoletoService
   TransferService                                                       |
      |                 |                 |                 |
   [Domain: Account] [Domain: Transaction] [Domain: PixCharge/PixKey] [Domain: Boleto]
                                          |
                    +---------------------+---------------------+
                    |                     |                     |
               IdempotencyKey        OutboxEvent        Caffeine/Redis
                    |                     |                     |
                    +---------------------+---------------------+
                                          |
                                   PostgreSQL 17 (Flyway)
```

**Modules and responsibilities:**

- `account` — accounts, opening, blocking, unblocking, closing, balance/statement query
- `transaction` — deposit, withdrawal, transfer, history, transaction auditing
- `pix` — PIX charges, PIX keys, payment webhook (IP allowlist + mTLS to Efí)
- `boleto` — boleto issuance, payment webhook, expiration scheduling
- `auth` — registration, login, RS256 JWT + key rotation, JWKS, TOTP MFA, API Keys, RBAC, lockout, rate limiting, audit log
- `compliance` — CPF/CNPJ validation via BrasilAPI
- `shared` — idempotency, outbox, global exceptions, observability (tracing/metrics), shared config, schedulers (ShedLock)

**Database:** PostgreSQL 17, schema managed exclusively by Flyway (`ddl-auto=validate` in production).
**Cache/security state:** Redis 7 (OAuth tokens in Caffeine per instance; JWT blacklist, rate limiting, lockout, TOTP replay in Redis).
**External integrations:** Efí Bank (PIX and boleto) via WebClient with mTLS (PKCS#12); BrasilAPI (CPF/CNPJ).

---

## 5. Technology stack

- Java 21 (LTS), Spring Boot 4.0.3
- Spring MVC (synchronous API) + WebClient (HTTP clients for PSPs)
- Spring Data JPA + Hibernate, Flyway (migrations)
- PostgreSQL 17, Redis 7
- Spring Security, JJWT (RS256 JWT), Caffeine (local cache)
- Resilience4j (retry + circuit breaker), Spring Retry, ShedLock (distributed schedulers)
- Micrometer + OpenTelemetry (metrics and OTLP tracing), Actuator + Prometheus
- Lombok, Jakarta Validation
- Tests: JUnit 5, Testcontainers (PostgreSQL 17, Redis 7), WireMock, Awaitility, Spring Boot Test

---

## 6. Development commands

```bash
# Clone and enter the repository
git clone <repo>
cd banking-mvp

# Configure environment
cp .env.example .env.local   # or .env, according to the project
# Fill in POSTGRES_*, EFI_*, JWT_*, AUTH_ENCRYPTION_KEY, MANAGEMENT_USER/PASSWORD
# EFI_TRUSTSTORE_PATH and EFI_TRUSTSTORE_PASSWORD are required for integration and E2E tests

# Start infrastructure (PostgreSQL 17, Redis 7, Prometheus, Grafana, Jaeger)
docker compose up -d

# Compile
./mvnw -q compile

# Run integration tests (requires Docker for Testcontainers + trust store)
export EFI_TRUSTSTORE_PATH=src/test/resources/test-cert.p12
export EFI_TRUSTSTORE_PASSWORD=changeit
./mvnw test -Dspring.profiles.active=integration-test

# Run E2E against Efí Bank sandbox (requires real credentials + JDK cacerts trust store)
export EFI_TRUSTSTORE_PATH=/path/to/java/lib/security/cacerts
export EFI_TRUSTSTORE_PASSWORD=changeit
./mvnw test -Dspring.profiles.active=e2e-test

# Run application locally (dev profile)
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# Build artifact (tests skipped; run in CI)
./mvnw package -DskipTests

# Docker
docker build -t banking-mvp .

# --- Code quality toolchain (report-only unless noted) ---
# Compile with lint warnings
./mvnw -q compile
# Build + Checkstyle (report-only; produces target/checkstyle-result.xml)
./mvnw verify -DskipTests
# Auto-format sources with Google Java Format (modifies files)
./mvnw spotless:apply
# Verify formatting without modifying files
./mvnw spotless:check
# PMD static analysis (report-only)
./mvnw pmd:check
# SpotBugs + FindSecBugs bytecode analysis (report-only)
./mvnw spotbugs:check
# Generate API docs with DocLint (target/site/apidocs/)
./mvnw javadoc:javadoc -Ddoclint=all
# ArchUnit architectural validation
./mvnw test -Dtest='*ArchitectureTest,*' -DfailIfNoTests=false
# JaCoCo coverage report
./mvnw -P coverage verify -DskipTests
# Full quality gate (fail-fast; opt-in, post-baseline)
./mvnw -P quality verify
# Dependency vulnerability scan
./mvnw -P security dependency-check:check
# CycloneDX SBOM
./mvnw -P security cyclonedx:makeAggregateBom
```

**Local infrastructure endpoints:**

| Service            | Address                                     |
| ------------------ | ------------------------------------------- |
| Application        | `http://localhost:8085`                     |
| PostgreSQL         | `localhost:5434`                            |
| Redis              | `localhost:6379`                            |
| Swagger UI         | `http://localhost:8085/swagger-ui.html`     |
| Health check       | `http://localhost:8085/actuator/health`     |
| Prometheus metrics | `http://localhost:8085/actuator/prometheus` |
| Prometheus UI      | `http://localhost:9090`                     |
| Grafana            | `http://localhost:3000`                     |
| Jaeger UI          | `http://localhost:16686`                    |

---

## 7. Code conventions

- **Code language:** identifiers, comments, commit messages, and ADRs in English.
- **Layers:** API (controllers) → Service (orchestration/transaction) → Domain (entities/value objects) → Infrastructure (JPA repositories, gateways, config).
- **Transactions:** `@Transactional` on services; `TransactionTemplate` on `PixService` (standardization, ADR-014).
- **Exceptions:** `BusinessException` (base) + `FaultCode` with pattern `BANKING_<DOM>_<SEQ>`; `GlobalExceptionHandler` maps to `ErrorResponse`.
- **Validation:** Jakarta Validation on request DTOs.
- **Logging:** SLF4J (`@Slf4j` via Lombok); do not log sensitive data (document, password, API key).
- **Lombok:** `@RequiredArgsConstructor`, `@Slf4j`, records for DTOs; annotation processor in `maven-compiler-plugin`.
- **Do not use:** `RestTemplate` (use `WebClient`); `ddl-auto=update` in production; sensitive fields in logs.

---

## 8. Test expectations

- Integration tests extend `AbstractIntegrationTestSupport` (Testcontainers PostgreSQL 17 + Redis 7, `integration-test` profile).
- Test support in `src/test/java/com/miqu3iasg/banking_mvp/shared/support/`.
- Concurrency scenarios use `runConcurrent` / `runConcurrentTimed` (up to 12 threads, `FUTURE_TIMEOUT_SECONDS = 30`).
- Valid test CPFs generated with `generateCpf(seed)`.
- E2E tests (profile `e2e-test`) require real Efí Bank credentials — do not run in CI without credentials.
- No flaky tests: do not use `Thread.sleep` for synchronization; use Awaitility when needed.

---

## 9. Documentation expectations

- Documentation is a first-class deliverable, written in the same PR as the change it describes.
- New features: update `README.md` if it affects flow/API/data model, and create/update ADR in `docs/adr/` when the decision is hard to reverse.
- Keep `docs/` synchronized with implementation (see `docs/guides/documentation-guidelines.md`).
- Language: English, consistent with `README.md`.

---

## 10. Important architectural constraints

- **Flyway is the sole schema owner.** Hibernate never alters the schema in production (`ddl-auto=validate`). Schema changes require an explicit Flyway migration.
- **No message broker.** The Outbox replaces Kafka/RabbitMQ; eventual delivery with 5s polling (configurable).
- **Stateless.** `SessionCreationPolicy.STATELESS` (JWT API). No HTTP sessions.
- **mTLS to Efí Bank.** WebClient clients use client certificate PKCS#12 (`keyManager`) and server certificate validation (`trustManager`, ADR-011).
- **PIX webhook protected by IP allowlist** (`WebhookIpAllowlist`, `WebhookClientIpResolver`) + trusted-proxy check.

---

## 11. Rules for modifying existing functionality

1. Read the relevant ADR (if any) and the corresponding `README.md` section before changing `account`, `transaction`, `pix`, `boleto`, `auth`, or `shared`.
2. A behavior change and a refactoring go in **separate commits** (do not mix).
3. Every new mutating operation needs idempotency (`X-Idempotency-Key`) and outbox if it emits events.
4. Schema changes require a Flyway migration + update to the data model in `README.md`.
5. Architecture decision changes require a new ADR (do not rewrite accepted ADRs; create one that supersedes the old one).
6. Do not weaken CI gates, ArchUnit/forbidden-apis rules (if applicable), or security invariants to make something pass.

---

## 12. Instructions for adding new features

1. Open an issue (or discuss) for scope and approach agreement, except for obvious one-line fixes.
2. Create a branch from `main` using `<type>/<kebab-description>`, e.g. `feat/pix-charge-expiration`, `fix/boleto-webhook-ip`, `docs/adr-outbox-retry`.
3. Write the test first (TDD), then the minimal implementation, then refactor.
4. Commit small and often using Conventional Commits (see `docs/guides/commit-guidelines.md`).
5. Document in the same change: `README.md`, ADR if applicable, guides if they become outdated.
6. Open a PR filling out the template in `.github/PULL_REQUEST_TEMPLATE.md` and see `docs/guides/pull-request-guidelines.md`.

---

## 13. Instructions for managing dependencies

- Dependency management via Maven (`pom.xml`), parent `spring-boot-starter-parent 4.0.3`.
- Do not add dependencies without justification; prefer Spring Boot starters.
- Versions managed by Spring Boot / Spring Cloud BOM whenever possible; fixed versions only when necessary (e.g. `commons-codec 1.19.0`, `wiremock-standalone 3.6.0`, `awaitility 4.2.0`, `shedlock 6.3.0`).
- Test dependencies have `test` scope (Testcontainers, WireMock, Awaitility, Spring Boot Test slices).
- Lombok is `optional` and excluded from the fat jar (`spring-boot-maven-plugin`).
- Do not add I/O, clock, or thread libraries that violate layers (the project has no determinism restriction like GeoDB, but maintain layer separation).

---

## 14. Repository-specific pitfalls and things agents should avoid

- **Do not confuse packages:** there are two packages with `AccountStatus` — `com.miqu3iasg.banking.auth.domain.AccountStatus` and `com.miqu3iasg.banking.account.domain.AccountStatus` — use the full package name.
- **Do not use `ddl-auto=update` nor enable the `dev` profile in production** (CI blocks this via `dev-profile-guard`).
- **Do not remove `Propagation`/`TransactionSynchronization` from `IdempotencyService.completeKey` without understanding atomicity (ADR-010).**
- **Do not change lock order in `TransferService`** (deadlock risk, ADR-003).
- **Do not log sensitive data** (CPF, password, API key, card number).
- **Do not commit directly to `main`.** Work on branches and open PRs.
- **Do not force-push to `main`.** Force-push only on your own feature branch (`--force-with-lease`).
- **Do not ignore `docs/`:** the `docs/` directory is now versioned; keep it synchronized with the code.
- The `tests/load/` directory contains k6 scenarios; do not confuse them with Maven unit tests.
- The `openspec/` directory contains change specification artifacts (not user documentation).

---

## 15. When to ask for help / open an ADR

- If documentation is silent or ambiguous, ask or propose an ADR; do not invent protocol or decision details.
- If you find a conflict between documents, report it; do not silently choose one side. Precedence: `README.md` > `docs/overview/` > ADRs (for architecture decisions, the specific ADR wins).
- Never report metric, load, or coverage numbers that do not come from a real execution.
