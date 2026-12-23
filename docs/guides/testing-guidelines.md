# Testing guidelines — banking-mvp

For a banking platform, "the tests pass" is not, by itself, evidence of correctness. Bugs live in rare interleavings of network failures, database failures, and concurrency, and their consequence can be an incorrect balance or lost money. Testing in banking-mvp has two goals: **drive the design with fast, precise tests (TDD)** and **detect regressions in critical financial operations**.

This guide is written in **English** and distinguishes existing testing practices from recommendations for future development.

---

## 1. Principles

1. **Tests first (TDD).** New behavior and bug fixes start with a failing test. No production code is written before a failing test exists.
2. **Every test is intentional.** A test must verify something that can be broken, or behavior that is still little-known. Never write a test that merely asserts a tautology, a constant, or something that cannot fail.
3. **Simulate production as much as possible.** Tests should mirror the production environment within project limitations:
   - Integration tests use Testcontainers with real PostgreSQL 17 and Redis 7 (not in-memory substitutes).
   - Payment flows use WireMock to simulate Efí Bank responses realistically.
   - Do not use `Thread.sleep` for synchronization; use Awaitility when waiting for an asynchronous condition.
4. **Reproduce, then fix.** A failure that cannot be reproduced reliably is first made reproducible.
5. **Every bug becomes a permanent regression.** A bug fix includes its regression test in the same commit.
6. **No flaky tests.** Do not use `Thread.sleep` for synchronization; use Awaitility when you need to wait for an asynchronous condition.
7. **Evidence, not adjectives.** Results that go into documentation come from real executions.
8. **Thoroughly test behavioral changes.** Each change that slightly alters the behavior of a flow must be thoroughly tested, covering happy path, error conditions, concurrency, and edge cases.

---

## 2. Existing test layers

The project uses JUnit 5 with Spring Boot Test and Testcontainers support.

| Layer | Tool | What it covers | How to run |
|---|---|---|---|
| Unit | JUnit 5, AssertJ | Isolated classes and functions (e.g. document validators, fault codes) | `./mvnw test` |
| Integration | JUnit 5, Testcontainers (PostgreSQL 17 + Redis 7) | JPA repositories, services with real database, transactional behavior | `./mvnw test -Dspring.profiles.active=integration-test` |
| E2E | JUnit 5, Testcontainers + WireMock | Full flows against Efí Bank sandbox simulation | `./mvnw test -Dspring.profiles.active=e2e-test` |
| Concurrency | JUnit 5, `ExecutorService`, `CountDownLatch` | Race conditions in deposits, withdrawals, transfers (up to 12 threads) | Part of the integration suite |
| Architecture | Custom architecture tests | Absence of `SystemUserId` in production, service requires `userId` | Part of the test suite |

### Integration tests

All integration tests extend `AbstractIntegrationTestSupport`, located at:

`src/test/java/com/miqu3iasg/banking_mvp/shared/support/AbstractIntegrationTestSupport.java`

It provides:
- Testcontainers PostgreSQL 17 and Redis 7 (`@Container`, with reuse)
- `integration-test` profile and `ddl-auto=create-drop`
- Concurrency utilities (`runConcurrent`, `runConcurrentTimed`)
- Test constants (CPFs, amounts, `TEST_USER_ID`, `CONCURRENT_THREADS = 12`, `FUTURE_TIMEOUT_SECONDS = 30`)
- Helper methods (`openChecking`, `requireTransaction`, `loadBalance`, `clearAllCaches`, etc.)

### E2E tests

The `e2e-test` profile runs against the Efí Bank sandbox and **requires real credentials**. Do not run in CI without credentials configured.

---

## 3. Organization and naming conventions

- Unit tests sit next to the package of the class under test, under `src/test/java/`.
- Integration tests use the `IT` suffix (e.g. `ApiKeyRepositoryIT`, `UserServiceIT`).
- Controller/web tests use `Test` or `IT` suffix (e.g. `PixWebhookControllerTest`, `BoletoWebhookIntegrationTest`).
- E2E tests use the `E2eTest` suffix and run under the `e2e-test` profile.
- Test support lives in `src/test/java/com/miqu3iasg/banking_mvp/shared/support/`.
- Authentication fixtures live in `src/test/java/com/miqu3iasg/banking/auth/fixture/`.
- k6 load test scenarios live in `tests/load/`.

---

### Required environment variables by test category

| Variable | Required for | Purpose | Value source |
|----------|-------------|---------|-------------|
| `EFI_TRUSTSTORE_PATH` | Integration, E2E | PKCS#12 truststore for Efí Bank server certificate validation | `src/test/resources/test-cert.p12` (integration) or JDK cacerts (E2E) |
| `EFI_TRUSTSTORE_PASSWORD` | Integration, E2E | Truststore password | `changeit` |
| `EFI_CLIENT_ID` | E2E | Efí Bank OAuth client ID | `.env` |
| `EFI_CLIENT_SECRET` | E2E | Efí Bank OAuth client secret | `.env` |
| `EFI_CERT_PATH` | E2E | PKCS#12 client certificate path | `.env` |
| `EFI_CERT_PASSWORD` | E2E | Client certificate password | `.env` |
| `EFI_PIX_KEY` | E2E | Default PIX key for charge creation | `.env` |
| `EFI_WEBHOOK_URL` | E2E | Public webhook URL for PIX callbacks | `.env` |
| `EFI_BOLETO_NOTIFICATION_URL` | E2E | Webhook URL for boleto notifications | `.env` |

---

### Environment preparation sequence (per shell session)

**Step 1 — Install prerequisites**

Java 21, Maven 3.9+ (wrapper included), Docker Compose.

**Step 2 — Start infrastructure**

```bash
docker compose up -d
```

This starts PostgreSQL 17, Redis 7, Prometheus, Grafana, and Jaeger. Verify health:

```bash
pg_isready -h localhost -p 5434 -U test
redis-cli -h localhost -p 6379 ping
```

**Step 3 — Load credentials into the current shell**

Credential values must reach the actual test process. Export them in the same shell where Maven runs:

```bash
set +x
set -a
source .env.local   # or your secret source
set +a
```

Verify required variables are present without printing values:

```bash
: "${EFI_TRUSTSTORE_PATH:?Missing EFI_TRUSTSTORE_PATH}"
: "${EFI_TRUSTSTORE_PASSWORD:?Missing EFI_TRUSTSTORE_PASSWORD}"
```

> **Common mistake:** Running `export` in one shell and then launching Maven in a different shell does not preserve the variables. Always export and run tests in the same shell session.

**Step 4 — Activate the correct Spring profile**

- `integration-test` — integration tests with Testcontainers PostgreSQL 17 + Redis 7
- `e2e-test` — E2E tests against Efí Bank sandbox

**Step 5 — Execute tests**

See section 6 for exact commands.

---

## 4. Test structure and readability

- A test verifies **one specific behavior**.
- Name tests with the pattern `should<Behavior>When<Condition>` (in English).
- Use Given/When/Then implicitly: prepare, execute, assert.
- Do not put complex logic in tests; extract to helper methods or fixtures when there is repetition.
- Avoid tests that depend on execution order or shared state between tests.

---

## 5. Fixtures, mocks, stubs, and test data

- Authentication fixtures: `AuthFixture` and `TestDataFactory` in `src/test/java/com/miqu3iasg/banking/auth/fixture/`.
- Valid test CPFs are generated with `generateCpf(seed)` (defined in `AbstractIntegrationTestSupport`).
- Do not use database mocks in integration tests; use Testcontainers with real PostgreSQL and Redis.
- Use WireMock to simulate Efí Bank in E2E tests when real credentials are unavailable.

---

## 6. How to run tests

All commands run from the repository root using the Maven wrapper (`./mvnw`). Export required environment variables **in the same shell** before running Maven.

### Unit tests

No infrastructure or credentials required.

```bash
./mvnw test
```

### Integration tests (Testcontainers + real PostgreSQL 17 + Redis 7)

Requires Docker and Testcontainers. Start Docker Compose first:

```bash
docker compose up -d
```

Export trust store variables (required by `EfiWebClientConfig.buildTrustManagerFactory()`):

```bash
export EFI_TRUSTSTORE_PATH=src/test/resources/test-cert.p12
export EFI_TRUSTSTORE_PASSWORD=changeit
```

Run integration tests:

```bash
./mvnw test -Dspring.profiles.active=integration-test
```

Run a single integration test class:

```bash
export EFI_TRUSTSTORE_PATH=src/test/resources/test-cert.p12
export EFI_TRUSTSTORE_PASSWORD=changeit
./mvnw test -Dtest=AccountServiceIntegrationTest -Dspring.profiles.active=integration-test
```

### E2E tests (Efí Bank sandbox)

Requires real Efí Bank sandbox credentials and network access to `pix-h.api.efipay.com.br` / `boleto-h.api.efipay.com.br`. Use the JDK cacerts truststore (contains Efí Bank server CA):

```bash
export EFI_CLIENT_ID='...'
export EFI_CLIENT_SECRET='...'
export EFI_CERT_PATH='file:/path/to/certificate.p12'
export EFI_CERT_PASSWORD=''
export EFI_PIX_KEY='...'
export EFI_WEBHOOK_URL='https://example.com/webhook/pix?ignorar='
export EFI_BOLETO_NOTIFICATION_URL='https://example.com/webhook/boleto'
export EFI_TRUSTSTORE_PATH=/path/to/java/lib/security/cacerts
export EFI_TRUSTSTORE_PASSWORD=changeit
```

Run E2E tests:

```bash
./mvnw test -Dspring.profiles.active=e2e-test
```

Run a single E2E test class:

```bash
./mvnw test -Dtest=EfiAuthGatewayE2eTest -Dspring.profiles.active=e2e-test \
  -DEFI_TRUSTSTORE_PATH=/path/to/java/lib/security/cacerts \
  -DEFI_TRUSTSTORE_PASSWORD=changeit
```

### Architecture tests

No external infrastructure required:

```bash
./mvnw test -Dtest='*ArchitectureTest,*' -DfailIfNoTests=false
```

### k6 load / stress tests

Requires k6 installed and the application running (dev profile). Scenarios live in `tests/load/`:

```bash
k6 run tests/load/login.js
k6 run tests/load/pix-charge.js
k6 run tests/load/deposit-transfer.js
k6 run tests/load/pix-webhook.js
```

### Complete local test suite

Execute all applicable categories (unit + integration + architecture + E2E + k6):

```bash
# Unit + integration + architecture
export EFI_TRUSTSTORE_PATH=src/test/resources/test-cert.p12
export EFI_TRUSTSTORE_PASSWORD=changeit
./mvnw test -Dspring.profiles.active=integration-test

# Architecture
./mvnw test -Dtest='*ArchitectureTest,*' -DfailIfNoTests=false

# E2E (requires real credentials)
export EFI_TRUSTSTORE_PATH=/path/to/java/lib/security/cacerts
export EFI_TRUSTSTORE_PASSWORD=changeit
./mvnw test -Dspring.profiles.active=e2e-test

# k6 (requires running application)
k6 run tests/load/*.js
```

### Local testing vs CI testing

The complete local test suite includes **all** applicable test categories. Standard GitHub Actions CI is deliberately limited to unit and integration tests:

| Test category | Executed locally? | Executed in CI? | Reason for CI exclusion |
|---------------|-------------------|-----------------|-------------------------|
| Unit tests | Yes | Yes | — |
| Integration tests (Testcontainers) | Yes | Yes | — |
| Architecture tests | Yes | Yes | — |
| E2E tests (Efí Bank sandbox) | Yes | **No** | Requires real Efí Bank sandbox credentials and network access |
| k6 load / stress / performance | Yes | **No** | Requires k6 binary and a running application endpoint |

E2E tests and k6 load tests **must remain executable locally**. They are not disabled, not excluded by build configuration, and their source files must not be deleted.

CI runs `./mvnw test`. Because integration tests require `EFI_TRUSTSTORE_PATH` and `EFI_TRUSTSTORE_PASSWORD`, CI must provide these system properties for integration tests to execute successfully.

---

## 7. Troubleshooting commands

### Verify Docker and Testcontainers

```bash
# Docker daemon available
docker info >/dev/null 2>&1 && echo "Docker OK" || echo "Docker NOT available"

# Containers running
docker compose ps

# Testcontainers can pull images (during integration test execution)
```

### Verify service health

```bash
# PostgreSQL
pg_isready -h localhost -p 5434 -U test

# Redis
redis-cli -h localhost -p 6379 ping
```

### Verify required variables without exposing values

```bash
: "${EFI_TRUSTSTORE_PATH:?Missing EFI_TRUSTSTORE_PATH}"
: "${EFI_TRUSTSTORE_PASSWORD:?Missing EFI_TRUSTSTORE_PASSWORD}"
echo "Required variables present"
```

### Inspect test execution reports

```bash
# Surefire reports are in target/surefire-reports/
cat target/surefire-reports/*.txt
```

### Common mistakes

| Mistake | Symptom | Fix |
|---------|---------|-----|
| Exported variables in one shell, ran Maven in another | Context fails to load (`EFI_TRUSTSTORE_PATH must be set`) | Export and run in the same shell session |
| Wrong Spring profile | Wrong database configuration or no credentials | Use `-Dspring.profiles.active=integration-test` or `e2e-test` |
| Missing trust store for integration tests | `EFI_TRUSTSTORE_PATH must be set to validate the Efí Bank server certificate (mTLS)` | Set `-DEFI_TRUSTSTORE_PATH` and `-DEFI_TRUSTSTORE_PASSWORD` |
| Missing trust store for E2E tests | SSL handshake failure (`unable to find valid certification path`) | Use JDK cacerts as `EFI_TRUSTSTORE_PATH` |
| E2E `notification_url` validation error | 400 BAD_REQUEST from Efí Bank sandbox | Export `EFI_BOLETO_NOTIFICATION_URL` and `EFI_WEBHOOK_URL` |
| Assuming `mvn test` ran all tests | Surefire reports show only a subset | Check `target/surefire-reports/` for actual test counts |

---

## 8. How to interpret results


- `BUILD SUCCESS`: all tests passed.
- `BUILD FAILURE`: check `target/surefire-reports/` for details of each failure.
- CI uploads Surefire reports as an artifact (`target/surefire-reports/`).

---

## 9. Coverage expectations

The project does not impose a formal minimum coverage percentage. The expectation is:

- Every new mutating feature has idempotency and transaction tests.
- Every bug fix has a regression test that would fail without the fix.
- Critical financial paths (transfer, deposit, withdrawal, PIX charge, webhook) have integration tests and concurrency scenarios.

---

## 10. Test requirements for bug fixes

- The regression test is written **before** the fix (TDD) and fails for the right cause.
- The test and the fix go in the **same commit** (to keep history green).
- If the bug was found in production or in E2E testing, document how it was reproduced.

---

## 11. Test requirements for new features

- Every new mutating endpoint requires an idempotency test (`X-Idempotency-Key`).
- Every new flow that emits events requires an outbox test.
- Concurrency scenarios use `runConcurrent` / `runConcurrentTimed` with up to 12 threads and a 30-second timeout.
- Database tests use the `integration-test` profile with Testcontainers.

---

## 12. Guidelines to avoid flaky tests

- Do not use `Thread.sleep` for synchronization. Use Awaitility (`await().atMost(...).until(...)`).
- Do not depend on wall-clock time for timing assertions; use reasonable margins.
- Do not depend on execution order between tests of different classes.
- Do not use random data without a fixed seed when reproducibility matters.
- Clear caches between tests when necessary (`clearAllCaches()`).

---

## 13. Examples based on project tests

Idempotent deposit scenario (example based on existing tests):

```java
@Test
void shouldCreditOnlyOnceForSameIdempotencyKey() {
    // Given: account opened
    var account = openChecking(CPF_1);

    // When: two deposits with the same idempotency key, concurrently
    var result1 = depositService.deposit(account.id(), AMOUNT_100, IDEMPOTENCY_KEY, TEST_USER_ID);
    var result2 = depositService.deposit(account.id(), AMOUNT_100, IDEMPOTENCY_KEY, TEST_USER_ID);

    // Then: only one transaction is created and balance reflects a single credit
    assertEquals(AMOUNT_100, loadBalance(account.id()));
    assertEquals(1, transactionRepository.findByIdempotencyKey(IDEMPOTENCY_KEY).size());
}
```

Concurrent transfer scenario (lock ordering):

```java
@Test
void concurrentTransfersBetweenSamePairDoNotDeadlock() throws Exception {
    // Given: two accounts with balance
    var origin = openChecking(CPF_1);
    var destination = openChecking(CPF_2);

    // When: several simultaneous transfers between the same pair
    var result = runConcurrent(CONCURRENT_THREADS, i -> {
        transferService.transfer(origin.id(), destination.id(), AMOUNT_10, BRL, "t", TEST_USER_ID);
    });

    // Then: no failures and consistent balances
    assertTrue(result.failures().isEmpty());
}
```

---

## 14. For AI agents

When writing tests, follow the patterns above: use `AbstractIntegrationTestSupport` for integration tests, write the test first (TDD), include idempotency tests for mutating operations, avoid `Thread.sleep`, and never report execution results you did not actually perform.
