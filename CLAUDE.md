# CLAUDE.md

@AGENTS.md

The file above is the shared source of truth for every agent. This file only adds what is specific to working with Claude Code. If the two ever conflict, resolve the conflict; do not follow one silently.

---

## Project overview

**banking-mvp** is a Brazilian banking platform (modular monolith) in **Spring Boot 4 / Java 21** with PIX and boleto payments via Efí Bank, identity and security (RS256 JWT, TOTP MFA, API Keys, RBAC), CPF/CNPJ validation, database-based idempotency, transactional outbox, PostgreSQL 17, Redis 7, and observability (OpenTelemetry, Prometheus, Grafana, Jaeger).

Project documentation is in **English**, starting with `README.md`.

---

## How to work in this repository

1. **Read `AGENTS.md` first.** It contains the non-negotiable rules: English-only code, TDD first, JavaDocs on everything, idempotency/outbox rules, commit discipline, and architectural constraints. This file (`CLAUDE.md`) does not duplicate that content.
2. **Before changing `account`, `transaction`, `pix`, `boleto`, `auth`, or `shared`,** read the relevant ADR (in `docs/adr/`) and the corresponding `README.md` section. State in the plan or PR description which ADRs and sections you are following.
3. **TDD first:** write a failing, intentional test before any production code. The test must verify something breakable or little-known, and simulate production as much as possible (Testcontainers, real databases, WireMock for PSP).
4. **JavaDocs on everything:** every class, every method, and every non-obvious decision or behavior (hidden flows, hidden dependencies) must be documented via JavaDocs.
5. **Keep the idempotency and outbox rules.** Every new mutating operation needs `X-Idempotency-Key`; events leave through the `outbox_events` table in the same DB transaction.
6. **Do not touch the lock order in `TransferService`** (ascending UUID pessimistic locking — ADR-003).
7. **Do not enable the `dev` profile nor change `ddl-auto` to `update` in production** (CI has a `dev-profile-guard`).
8. **JWT blacklist is fail-closed** (`auth.redis.fail-open=false`).
9. **Do not commit secrets:** `data/`, `certs/` and `.env` are ignored.
10. **Integration tests** extend `AbstractIntegrationTestSupport` (Testcontainers PostgreSQL 17 + Redis 7).
11. **Commit discipline:** maximum one commit per file for a single logical change; prefer committing hunks (`git add -p`); every commit uses Conventional Commits with a body describing what was done and why.
12. **Do not report metrics, load times, or coverage** that do not come from a real execution you can show.

---

## Relevant commands

```bash
./mvnw -q compile                                             # compile
./mvnw test -Dspring.profiles.active=integration-test         # integration tests (Docker)
./mvnw test -Dspring.profiles.active=e2e-test                 # E2E (real Efí Bank credentials)
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev         # run locally (dev)
docker compose up -d                                          # start infrastructure (PostgreSQL, Redis, Prometheus, Grafana, Jaeger)
```

---

## Navigating the codebase

- Entry point: `src/main/java/com/miqu3iasg/banking/BankingMvpApplication.java`
- Business packages: `.../banking/account`, `.../banking/transaction`, `.../banking/pix`, `.../banking/boleto`
- Cross-cutting packages: `.../banking/auth`, `.../banking/compliance`, `.../banking/shared`
- Global exceptions: `.../shared/exception/GlobalExceptionHandler.java`, `.../shared/exception/FaultCode.java`
- Idempotency: `.../shared/idempotency/IdempotentOperationExecutor.java`, `IdempotencyService.java`
- Outbox: `.../shared/outbox/OutboxProcessor.java`, `OutboxEventDispatcher.java`
- Security: `.../auth/config/SecurityConfig.java`, `.../auth/security/JwtAuthenticationFilter.java`
- Config: `.../shared/config/` (Jackson, Retry, Tracing, Efi, Webhook)

---

## Editing documentation

- All documents under `docs/` and root files (`README.md`, `AGENTS.md`, `CLAUDE.md`, `CONTRIBUTING.md`, `GLOSSARY.md`) are in **English**.
- ADRs follow the template in `docs/templates/adr-template.md`.
- PRs use the template in `.github/PULL_REQUEST_TEMPLATE.md`.
- Commit conventions: see `docs/guides/commit-guidelines.md`.
