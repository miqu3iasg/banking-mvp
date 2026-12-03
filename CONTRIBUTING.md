# Contribution — banking-mvp

**banking-mvp** is a Brazilian banking platform (modular monolith) in Spring Boot 4 / Java 21, with PIX and boleto payments via Efí Bank, identity and security (RS256 JWT, TOTP MFA, API Keys, RBAC), CPF/CNPJ validation, database-based idempotency, transactional outbox, PostgreSQL 17, and Redis 7. Contributions are welcome, and each one is evaluated against the rules of transactional consistency, idempotency, and security that define the project.

Read [`AGENTS.md`](./AGENTS.md) first: it contains the non-negotiable rules that every contributor (human or AI agent) must respect.

---

## Contribution philosophy

- **English everywhere.** All production code — identifiers, comments, JavaDocs, commit messages, and ADRs — is written in English.
- **Correctness before speed.** A duplicated operation or an incorrect balance costs more than any feature delivered late.
- **TDD first, build later.** No production code is written before a failing test exists. Every new feature starts with an intentional test that verifies something breakable or little-known.
- **JavaDocs on everything.** Every class, every method, and every non-obvious decision or behavior (hidden flows, hidden dependencies) must be documented via JavaDocs.
- **One change at a time.** Each PR, commit, and issue addresses a single topic. Do not mix refactoring with behavior change.
- **Documentation is code.** If your change affects flow, API, data model, or architecture decision, documentation must be updated in the same PR.
- **Do not fabricate evidence.** Do not report metrics, test counts, or load times that do not come from a real execution.

---

## Prerequisites

- Java 21 (Eclipse Temurin recommended)
- Maven 3.9+ (wrapper included: `./mvnw` / `mvnw.cmd`)
- Docker and Docker Compose (PostgreSQL 17, Redis 7, Prometheus, Grafana, Jaeger)
- Git

For E2E tests against the Efí Bank sandbox: real credentials (client ID, client secret, PKCS#12 certificate). Do not insert credentials into the repository.

---

## Local development setup

```bash
# 1. Clone the repository
git clone <repo>
cd banking-mvp

# 2. Create the environment variables file (not versioned)
cp .env.example .env.local   # adapt to the file name used in the project
# Fill in: POSTGRES_*, EFI_CLIENT_ID, EFI_CLIENT_SECRET, EFI_CERT_PATH,
#          EFI_CERT_PASSWORD, EFI_WEBHOOK_URL, AUTH_ENCRYPTION_KEY,
#          JWT_PRIVATE_KEY_PATH, JWT_PUBLIC_KEY_PATH,
#          MANAGEMENT_USER, MANAGEMENT_PASSWORD

# 3. Start infrastructure
docker compose up -d

# 4. Compile
./mvnw -q compile

# 5. Run integration tests (requires Docker)
./mvnw test -Dspring.profiles.active=integration-test

# 6. Run the application locally (dev profile)
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

**Useful local endpoints:**

| Service            | Address                                     |
| ------------------ | ------------------------------------------- |
| Application        | `http://localhost:8085`                     |
| PostgreSQL         | `localhost:5434`                            |
| Redis              | `localhost:6379`                            |
| Swagger UI         | `http://localhost:8085/swagger-ui.html`     |
| Health check       | `http://localhost:8085/actuator/health`     |
| Prometheus metrics | `http://localhost:8085/actuator/prometheus` |

---

## Development workflow

1. **Open an issue** for any change beyond an obvious one-line fix, so the approach is agreed before work begins. Comment to claim it.
2. **Create a branch** from `main` using `<type>/<kebab-description>`, e.g.:
    - `feat/pix-charge-expiration`
    - `fix/boleto-webhook-ip`
    - `docs/adr-outbox-retry`
3. **Write the test first (TDD).** See [`docs/guides/create-change.md`](./docs/guides/create-change.md) for the full TDD → code → commit → PR flow. A bug fix starts with a failing test or scenario.
4. **Implement the minimal change** that makes the test pass. Document every class and method via JavaDocs; document every non-obvious decision or behavior (hidden flows, hidden dependencies).
5. **Refactor**, if needed, keeping all tests green. Refactoring commits go separate from behavior-change commits.
6. **Commit.** Maximum one commit per file for a single logical change. Prefer committing hunks (`git add -p`) to keep the git tree detailed. Every commit uses Conventional Commits with a body describing what was done and why it was done. See [`docs/guides/commit-guidelines.md`](./docs/guides/commit-guidelines.md).
7. **Document in the same change.** `README.md`, ADR (when the decision is hard to reverse), JavaDocs, and guides if they become outdated. See [`docs/guides/documentation-guidelines.md`](./docs/guides/documentation-guidelines.md).
8. **Open a pull request** filling out the template in [`.github/PULL_REQUEST_TEMPLATE.md`](./.github/PULL_REQUEST_TEMPLATE.md). See [`docs/guides/pull-request-guidelines.md`](./docs/guides/pull-request-guidelines.md). Open as Draft until CI is green.

---

## Code standards

- Identifiers, comments, commit messages, and ADRs in **English**.
- Layers: API (controllers) → Service (orchestration/transaction) → Domain (entities/value objects) → Infrastructure (JPA repositories, gateways, config).
- Every mutating endpoint requires the `X-Idempotency-Key` header.
- Transfers use ordered pessimistic locking (`TransferService` — ADR-003).
- Deposits and withdrawals use optimistic locking (`@Version`) with retry (`RetryTemplate`).
- Schema managed exclusively by Flyway (`ddl-auto=validate` in production). Never use `update` in production.
- Do not log sensitive data (CPF, password, API key).
- JWT blacklist fail-closed (`auth.redis.fail-open=false`).

---

## Test requirements

- Integration tests extend `AbstractIntegrationTestSupport` (Testcontainers PostgreSQL 17 + Redis 7, `integration-test` profile).
- Test support in `src/test/java/com/miqu3iasg/banking_mvp/shared/support/`.
- Concurrency scenarios use `runConcurrent` / `runConcurrentTimed` (up to 12 threads, `FUTURE_TIMEOUT_SECONDS = 30`).
- Valid test CPFs generated with `generateCpf(seed)`.
- E2E tests (profile `e2e-test`) require real Efí Bank credentials — do not run in CI without credentials.
- No flaky tests: do not use `Thread.sleep` for synchronization; use Awaitility when needed.

---

## Documentation requirements

- Documentation is a first-class deliverable, written in the same PR as the change it describes.
- Language: English, consistent with `README.md`.
- New features: update `README.md` if it affects flow/API/data model; create/update ADR in `docs/adr/` when the decision is hard to reverse.
- Keep `docs/` synchronized with implementation (see [`docs/guides/documentation-guidelines.md`](./docs/guides/documentation-guidelines.md)).

---

## Commit conventions

The project uses **Conventional Commits**. See [`docs/guides/commit-guidelines.md`](./docs/guides/commit-guidelines.md) for full structure, types, scopes, good and bad message examples, and atomic commit rules.

Examples of good messages:

```text
feat(pix): add automatic PIX charge expiration

fix(auth): reject blacklisted JWT when Redis is unavailable

docs(adr): record transactional outbox decision
```

---

## Pull request process

See [`docs/guides/pull-request-guidelines.md`](./docs/guides/pull-request-guidelines.md) and the template in `.github/PULL_REQUEST_TEMPLATE.md`.

Summary:

- Title in Conventional Commits format: `feat(account): add account blocking`
- Description with what changes, why, related ADR/spec, phase, and how it was verified
- Checklist completed
- CI green before requesting review (open as Draft until then)
- Default merge strategy: rebase and merge (linear history)

---

## Code review expectations

- Does the change do what the title says, and nothing else?
- Are the tests meaningful (would they fail if the code were wrong)? No `sleep`, retries, or weakened assertions to pass?
- Is the description honest about risks and limitations?
- Reviewers focus by area (as in `docs/guides/pull-request-guidelines.md`): `account`, `transaction`, `pix`, `boleto`, `auth`, `shared`, docs/adr.
- Respond to every comment: fix it, or explain why not. Do not resolve a thread you did not address.

---

## CI requirements

CI (`.github/workflows/ci.yml`) runs on every push/PR to `main`:

1. **build-and-test:** `./mvnw test` (JDK 21)
2. **dev-profile-guard:** blocks the build if `spring.profiles.active=dev` is in `application.properties`
3. **vulnerability-scan:** Trivy (CRITICAL/HIGH block the build)
4. **docker-build-and-push:** builds and pushes the image to GHCR (only `main`)
5. **deploy-staging:** manual deploy to staging (only `main`)

A PR is merged only with CI green, all review threads resolved, and branch up to date with `main`.

---

## How to report bugs and propose improvements

| Type                                                                        | Where                                                      |
| --------------------------------------------------------------------------- | ---------------------------------------------------------- |
| Bug: wrong behavior, data loss, violated invariant, crash, recovery failure | Bug issue                                                  |
| Change or addition within planned scope                                     | Feature/improvement issue                                  |
| Architecture decision to propose or question                                | ADR / design proposal issue                                |
| Error, gap, or contradiction in documentation                               | Documentation issue                                        |
| Missing test, invariant, or verification capability                         | Test/verification gap issue                                |
| Question or "how do I...?"                                                  | Discussions (Q&A)                                          |
| Open idea or research direction                                             | Discussions (Ideas)                                        |
| Security vulnerability                                                      | Private security advisory. Do **not** open a public issue. |

Always search open and closed issues for duplicates before creating a new one.

---

## Related guides

| Guide                                                                                  | What it covers                                                              |
| -------------------------------------------------------------------------------------- | --------------------------------------------------------------------------- |
| [`docs/guides/create-change.md`](./docs/guides/create-change.md)                       | TDD → code → JavaDoc → commit (hunks) → PR flow for every change            |
| [`docs/guides/commit-guidelines.md`](./docs/guides/commit-guidelines.md)               | Conventional Commits, scopes, one commit per file, hunks, detailed git tree |
| [`docs/guides/pull-request-guidelines.md`](./docs/guides/pull-request-guidelines.md)   | Size, template, checklist, review, merge                                    |
| [`docs/guides/documentation-guidelines.md`](./docs/guides/documentation-guidelines.md) | Docs layout, ADR lifecycle, synchronization with code                       |
| [`docs/guides/testing-guidelines.md`](./docs/guides/testing-guidelines.md)             | TDD, test layers, organization, flaky tests                                 |
| [`docs/guides/coding-guidelines.md`](./docs/guides/coding-guidelines.md)               | Code standards, organization, naming, errors, logging, JavaDocs             |
