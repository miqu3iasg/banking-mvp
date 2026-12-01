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
- Test support lives in `src/test/java/com/miqu3iasg/banking_mvp/shared/support/`.
- Authentication fixtures live in `src/test/java/com/miqu3iasg/banking/auth/fixture/`.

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

```bash
# All tests (unit + integration with Testcontainers)
./mvnw test

# Only integration tests (integration-test profile)
./mvnw test -Dspring.profiles.active=integration-test

# Only E2E tests (requires real Efí Bank credentials)
./mvnw test -Dspring.profiles.active=e2e-test

# A single test class
./mvnw test -Dtest=AccountServiceIntegrationTest

# Compile without running tests
./mvnw -q compile
```

---

## 7. How to interpret results

- `BUILD SUCCESS`: all tests passed.
- `BUILD FAILURE`: check `target/surefire-reports/` for details of each failure.
- CI uploads Surefire reports as an artifact (`target/surefire-reports/`).

---

## 8. Coverage expectations

The project does not impose a formal minimum coverage percentage. The expectation is:

- Every new mutating feature has idempotency and transaction tests.
- Every bug fix has a regression test that would fail without the fix.
- Critical financial paths (transfer, deposit, withdrawal, PIX charge, webhook) have integration tests and concurrency scenarios.

---

## 9. Test requirements for bug fixes

- The regression test is written **before** the fix (TDD) and fails for the right cause.
- The test and the fix go in the **same commit** (to keep history green).
- If the bug was found in production or in E2E testing, document how it was reproduced.

---

## 10. Test requirements for new features

- Every new mutating endpoint requires an idempotency test (`X-Idempotency-Key`).
- Every new flow that emits events requires an outbox test.
- Concurrency scenarios use `runConcurrent` / `runConcurrentTimed` with up to 12 threads and a 30-second timeout.
- Database tests use the `integration-test` profile with Testcontainers.

---

## 11. Guidelines to avoid flaky tests

- Do not use `Thread.sleep` for synchronization. Use Awaitility (`await().atMost(...).until(...)`).
- Do not depend on wall-clock time for timing assertions; use reasonable margins.
- Do not depend on execution order between tests of different classes.
- Do not use random data without a fixed seed when reproducibility matters.
- Clear caches between tests when necessary (`clearAllCaches()`).

---

## 12. Examples based on project tests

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

## 13. For AI agents

When writing tests, follow the patterns above: use `AbstractIntegrationTestSupport` for integration tests, write the test first (TDD), include idempotency tests for mutating operations, avoid `Thread.sleep`, and never report execution results you did not actually perform.
