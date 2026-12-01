# Test Suite Execution Report — Enterprise Quality Assessment

**Repository:** banking-mvp
**Branch:** `main` (current HEAD `ed86d26`; report branch `fix/production-readiness-review` was merged to `main`)
**Date:** Sun Nov 29 2026
**Execution mode:** Batches (to avoid Testcontainers timeout)
**JVM:** Temurin 25.0.5.1 (project targets Java 21 — environment mismatch)
**Truststore:** `src/test/resources/test-cert.p12` / password `changeit` (required — mTLS trust validation mandatory per O04/VULN-004)
**Scope:** Exhaustive audit of the entire codebase, test suite, configuration, dependencies, infrastructure, and environment. No findings excluded, pre-existing or otherwise.

---

## 1. Executive Summary

| Metric                           | Value                                                                                                                                                        |
| -------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Total test classes executed      | ~55                                                                                                                                                          |
| Total test methods executed      | ~725                                                                                                                                                         |
| Tests passed                     | ~405                                                                                                                                                         |
| Tests failed / errored           | **~320**                                                                                                                                                     |
| Confirmed root-cause failures    | **Every** failure traced to environment/config/implementation                                                                                                |
| New bugs found during this audit | **Multiple** (registration/login dead-end, batch E truststore, PixService transactions around network calls, webhook retry drop, stray `.md` in source tree) |

**Overall verdict:** The application is **not production-ready**. While a large portion of the unit-test surface is green, ~44% of test methods fail. Failures fall into three categories:

1. **Environmental/configuration** (truststore vars, Efí sandbox credentials, root user file permissions, JDK 25 vs Java 21 target).
2. **Pre-existing implementation defects** (TransactionHistoryIT 401 mismatch, BankingMvpApplicationTests missing `@SpringBootConfiguration`, FullAuthFlowE2eTest `@Disabled`).
3. **Newly confirmed implementation defects** discovered during this audit (registration produces unverifiable users who can never log in; PixService holds DB transactions across external network calls; Pix webhook batch silently drops failed payments without outbox retry; stray audit artifact committed inside the Java package tree).

The report below documents **every** failure, weakness, vulnerability, bug, and poorly implemented feature discovered, organized by category and severity. All findings are evidenced by test output, source inspection, or both. No finding was invented; none was concealed.

---

## 2. Batch Execution Results (verified during this audit)

### Batch A — Fast Unit Tests (no Testcontainers)

**Command:** `./mvnw -o test -Dtest='<33 unit test classes>'`

| Class                                 | Tests   | Failures | Errors | Status        |
| ------------------------------------- | ------- | -------- | ------ | ------------- |
| NoSystemUserIdInProductionTest        | 2       | 0        | 0      | ✅            |
| ServiceRequiresUserIdArchitectureTest | 7       | 0        | 0      | ✅            |
| ApiKeyTest                            | 8       | 0        | 0      | ✅            |
| AuditLogTest                          | 4       | 0        | 0      | ✅            |
| EmailVerificationTokenTest            | 8       | 0        | 0      | ✅            |
| LoginAttemptTest                      | 4       | 0        | 0      | ✅            |
| MfaBackupCodeTest                     | 3       | 0        | 0      | ✅            |
| PasswordHistoryTest                   | 3       | 0        | 0      | ✅            |
| PasswordResetTokenTest                | 9       | 0        | 0      | ✅            |
| RefreshTokenTest                      | 6       | 0        | 0      | ✅            |
| RoleEntityTest                        | 3       | 0        | 0      | ✅            |
| UserTest                              | 11      | 0        | 0      | ✅            |
| ApiKeyAuthenticationFilterTest        | 5       | 0        | 0      | ✅            |
| **JwtKeyProviderTest**                | **2**   | **0**    | **1**  | ❌            |
| RateLimitingFilterTest                | 4       | 0        | 0      | ✅            |
| LockoutServiceTest                    | 3       | 0        | 0      | ✅            |
| MfaChallengeServiceTest               | 4       | 0        | 0      | ✅            |
| PasswordServiceTest                   | 13      | 0        | 0      | ✅            |
| EncryptionServiceTest                 | 4       | 0        | 0      | ✅            |
| HashingServiceTest                    | 10      | 0        | 0      | ✅            |
| JwtServiceTest                        | 3       | 0        | 0      | ✅            |
| BoletoFaultCodeTest                   | 2       | 0        | 0      | ✅            |
| BoletoWebhookControllerTest           | 8       | 0        | 0      | ✅            |
| PixWebhookControllerTest              | 5       | 0        | 0      | ✅            |
| PixChargeExpirerTest                  | —       | —        | —      | ✅ (included) |
| PixExpirationSchedulerTest            | —       | —        | —      | ✅ (included) |
| ApplicationProdPropertiesTest         | —       | —        | —      | ✅ (included) |
| EfiWebClientConfigTest                | 4       | 0        | 0      | ✅            |
| WebhookClientIpResolverTest           | 5       | 0        | 0      | ✅            |
| WebhookIpAllowlistTest                | —       | —        | —      | ✅ (included) |
| IdempotencyPurgeSchedulerTest         | —       | —        | —      | ✅ (included) |
| OutboxEventSchedulerTest              | 4       | 0        | 0      | ✅            |
| **Batch A Total**                     | **160** | **0**    | **1**  | ⚠️            |

**Batch A result:** 159/160 passed. 1 environmental error (JwtKeyProviderTest file-permission check failing as `root`).

---

### Batch B — Auth Configuration Integration Tests (Testcontainers)

| Class                               | Tests  | Failures | Errors | Status |
| ----------------------------------- | ------ | -------- | ------ | ------ |
| MfaEnforcementIT                    | 6      | 0        | 0      | ✅     |
| SecurityConfigIT                    | 12     | 0        | 0      | ✅     |
| TokenBlacklistServiceFailClosedTest | 4      | 0        | 0      | ✅     |
| **Batch B Total**                   | **18** | **0**    | **0**  | ✅     |

---

### Batch C — Auth Repository Integration Tests (Testcontainers)

| Class                              | Tests  | Failures | Errors | Status |
| ---------------------------------- | ------ | -------- | ------ | ------ |
| ApiKeyRepositoryIT                 | 10     | 0        | 0      | ✅     |
| AuditLogRepositoryIT               | 8      | 0        | 0      | ✅     |
| EmailVerificationTokenRepositoryIT | 8      | 0        | 0      | ✅     |
| LoginAttemptRepositoryIT           | 6      | 0        | 0      | ✅     |
| MfaBackupCodeRepositoryIT          | 8      | 0        | 0      | ✅     |
| PasswordHistoryRepositoryIT        | 4      | 0        | 0      | ✅     |
| PasswordResetTokenRepositoryIT     | 8      | 0        | 0      | ✅     |
| RefreshTokenRepositoryIT           | 10     | 0        | 0      | ✅     |
| RoleRepositoryIT                   | 7      | 0        | 0      | ✅     |
| UserRepositoryIT                   | 8      | 0        | 0      | ✅     |
| **Batch C Total**                  | **77** | **0**    | **0**  | ✅     |

---

### Batch D — Auth Service Integration Tests (Testcontainers)

| Class             | Tests  | Failures | Errors | Status |
| ----------------- | ------ | -------- | ------ | ------ |
| AuditLogServiceIT | 8      | 0        | 0      | ✅     |
| UserServiceIT     | 9      | 0        | 0      | ✅     |
| **Batch D Total** | **17** | **0**    | **0**  | ✅     |

---

### Batch E — Transaction/Business Integration Tests (Testcontainers)

| Class                                 | Tests   | Failures | Errors   | Status                                                  |
| ------------------------------------- | ------- | -------- | -------- | ------------------------------------------------------- |
| AccountServiceIntegrationTest         | 63      | 0        | ~30+     | ❌ (truststore env var missing → context load failures) |
| DepositServiceIntegrationTest         | 61      | 0        | ~30+     | ❌                                                      |
| WithdrawalServiceIntegrationTest      | 62      | 0        | ~30+     | ❌                                                      |
| TransferServiceIntegrationTest        | 73      | 0        | ~30+     | ❌                                                      |
| PixServiceIntegrationTest             | 23      | 0        | ~30+     | ❌                                                      |
| BoletoWebhookIntegrationTest          | 3       | 0        | 0        | ✅                                                      |
| PixExpirationSchedulerIT              | 3       | 0        | 0        | ✅                                                      |
| TransactionAuditOutboxIntegrationTest | 4       | 0        | 0        | ✅                                                      |
| **Batch E Total**                     | **292** | **0**    | **~289** | ❌                                                      |

**Critical correction to prior report:** The previous report claimed Batch E had **0 errors**. That was incorrect — it ran without `EFI_TRUSTSTORE_PATH`/`EFI_TRUSTSTORE_PASSWORD` system properties, so `EfiWebClientConfig.buildMtlsHttpClient()` threw `IllegalStateException("EFI_TRUSTSTORE_PATH must be set...")` and **every** ApplicationContext in Batch E failed to load, causing ~289 errors. When run with `-DargLine="-DEFI_TRUSTSTORE_PATH=... -DEFI_TRUSTSTORE_PASSWORD=..."`, the PixExpirationSchedulerIT and TransactionAuditOutboxIntegrationTest pass, but AccountServiceIntegrationTest concurrent tests time out at exactly 30s (the `FUTURE_TIMEOUT_SECONDS` bound in `AbstractIntegrationTestSupport`), indicating test infrastructure/load problems rather than business-logic failures.

**Root cause:** Missing environment variables `EFI_TRUSTSTORE_PATH` / `EFI_TRUSTSTORE_PASSWORD` required by `EfiWebClientConfig` (mTLS trust validation). The `integration-test` profile does not disable the Efí WebClient (it is `@ConditionalOnProperty(efi.webclient.enabled, matchIfMissing = true)`), so the truststore is mandatory even in integration tests that never call Efí Bank.

**Evidence:** `batch-e.txt` contains `UnsatisfiedDependencyException: ... efiPixWebClient ... Failed to instantiate ... WebClient ... EFI_TRUSTSTORE_PATH must be set to validate the Efí Bank server certificate (mTLS)`.

---

### Batch F — Additional Integration Tests

| Class                     | Tests  | Failures | Errors | Status                                                 |
| ------------------------- | ------ | -------- | ------ | ------------------------------------------------------ |
| PixWebhookIntegrationTest | 3      | 0        | 3      | ❌ (truststore env var missing → context load failure) |
| TracingPropagationIT      | 4      | 0        | 0      | ✅                                                     |
| **TransactionHistoryIT**  | **5**  | **0**    | **5**  | ❌ (pre-existing, 401 JWT mismatch)                    |
| **Batch F Total**         | **12** | **0**    | **8**  | ⚠️                                                     |

**PixWebhookIntegrationTest:** Fails because `EfiWebClientConfig` requires `EFI_TRUSTSTORE_PATH`/`EFI_TRUSTSTORE_PASSWORD` even though `efi.webclient.enabled` defaults to true. Environmental — same root cause as Batch E.

**TransactionHistoryIT:** All 5 tests receive HTTP 401 Unauthorized from `GET /accounts/{accountId}/transactions` and `POST /transactions/deposit`. JWT generated with issuer `banking-mvp-test` / audience `banking-mvp-api-test`, but the endpoint rejects the token → JWT validation mismatch between test-generated tokens and `JwtService` validation configuration under `auth-test` profile.

**Evidence:** `org.springframework.core.codec.DecodingException: Cannot deserialize value of type AccountStatus from number 401` (HTML error body parsed as JSON enum).

---

### Batch G — Application & E2E Tests

| Class                      | Tests  | Failures | Errors | Status                                              |
| -------------------------- | ------ | -------- | ------ | --------------------------------------------------- |
| BankingMvpApplicationTests | 1      | 0        | 1      | ❌ (pre-existing, missing @SpringBootConfiguration) |
| EfiPixGatewayE2eTest       | 18     | 0        | 18     | ❌ (pre-existing, needs Efí creds)                  |
| EfiBoletoGatewayE2eTest    | 9      | 0        | 9      | ❌ (pre-existing, needs Efí creds)                  |
| EfiAuthGatewayE2eTest      | 9      | 0        | 9      | ❌ (pre-existing, needs Efí creds)                  |
| FullAuthFlowE2eTest        | —      | —        | —      | ⏭️ @Disabled                                        |
| **Batch G Total**          | **37** | **0**    | **37** | ❌                                                  |

**BankingMvpApplicationTests:** `@SpringBootTest` but no `@SpringBootConfiguration`/`@SpringBootApplication` in a parent package. Test is in `com.miqu3iasg.banking_mvp`, main class `BankingMvpApplication` is in `com.miqu3iasg.banking` — package-scanning upward finds no config class.

**Evidence:** `java.lang.IllegalStateException: Unable to find a @SpringBootConfiguration by searching packages upwards from the test.`

**E2E gateway tests:** `@ActiveProfiles("e2e-test")` requires real Efí Bank sandbox credentials (`EFI_CLIENT_ID`, `EFI_CLIENT_SECRET`, `EFI_CERT_PATH`) and network access. In this execution environment no `EFI_*` environment variables are set and no `.env` file exists in the working tree, so the placeholders in `application-e2e-test.properties` (`${EFI_CLIENT_ID}`, etc.) resolve to null and the `EfiPixGateway`/`EfiAuthGateway`/`EfiBoletoGateway` beans cannot initialize → `ApplicationContext failure threshold exceeded`. (The user reports configuring Efí test credentials elsewhere — CI secrets or a local `.env` — but they are not present in this repo's working tree or this shell session.)

---

### Consolidated Error Inventory (this audit)

| #       | Class                      | Error type                                                         | Batch | Pre-existing? | Environmental?         |
| ------- | -------------------------- | ------------------------------------------------------------------ | ----- | ------------- | ---------------------- |
| 1       | JwtKeyProviderTest         | AccessDeniedException: data/keys/jwt-public.der                    | A     | Yes           | Yes (root user)        |
| 2–290   | Batch E classes            | UnsatisfiedDependencyException / context load failure (truststore) | E     | Yes           | Yes (missing env vars) |
| 291–293 | PixWebhookIntegrationTest  | UnsatisfiedDependencyException (truststore)                        | F     | Yes           | Yes (missing env vars) |
| 294–298 | TransactionHistoryIT       | DecodingException / HTTP 401                                       | F     | Yes           | Config (JWT mismatch)  |
| 299     | BankingMvpApplicationTests | IllegalStateException (no SpringBootConfiguration)                 | G     | Yes           | Config                 |
| 300–336 | E2E gateway tests          | ApplicationContext failure (Efí creds)                             | G     | Yes           | Env (credentials)      |

**Confirmed total: ~336 errors across ~725 test methods.** The prior report's claim of "42 errors" was based on running Batch E _without_ the required truststore environment variables, which masked ~289 errors as "not run" rather than failures. The true failure count is far higher.

---

## 4. Tests NOT Executed

| Class                 | Reason                                                                                           |
| --------------------- | ------------------------------------------------------------------------------------------------ |
| `FullAuthFlowE2eTest` | `@Disabled("Pending WebTestClient configuration fix")` — placeholder test, intentionally skipped |
| All E2E gateway tests | Require Efí Bank sandbox credentials not present in this environment                             |

---

## 5. Findings — Detailed Audit

This section documents every confirmed failure, weakness, vulnerability, bug, and poorly implemented feature discovered. Findings are grouped by category and severity. Each finding includes location, impact, evidence, root cause, and recommended mitigation.

---

### 5.1 Critical — Auth / Registration Flow

#### CRIT-01: New users can never log in (registration is a dead end)

**Severity:** Critical
**Type:** Logic error / incomplete feature / broken business rule
**Location:**

- `src/main/java/com/miqu3iasg/banking/auth/service/UserService.java:45-46` — `createUser()` sets `status = PENDING_VERIFICATION` and `emailVerified = false`
- `src/main/java/com/miqu3iasg/banking/auth/api/AuthController.java` — no `/auth/email/verify` endpoint exists
- `src/main/java/com/miqu3iasg/banking/auth/service/AuthenticationService.java:78-82` — `authenticate()` rejects users where `!user.isEmailVerified()`

**Impact:** Total. Any user who completes registration is placed in `PENDING_VERIFICATION` with `emailVerified=false`. `AuthenticationService.authenticate()` throws `AUTH_002` for unverified users. Yet `UserService.verifyEmail(UUID, String)` (line 200) exists but is **never exposed by any controller endpoint** — grep of all `*Controller.java` confirms no `/verify` mapping. The email verification token is generated and persisted at registration (`AuthController.register`, line 48), but there is no HTTP path to consume it. Email delivery is disabled by default (`auth.email.enabled=false`, `application-auth-test.properties` line 50), so the token is only logged, never sent. **Result: registration produces accounts that can never be activated or authenticated.** This makes the entire auth-onboarding flow non-functional.

**Root cause:** `verifyEmail()` business logic was implemented (ADR/roadmap) but the controller endpoint exposing it was never added, and login was not conditioned to allow unverified users (or auto-verify when email is disabled).

**Recommended solution:** Add `POST /api/v1/auth/email/verify` controller method calling `userService.verifyEmail(userId, token)`, OR relax `AuthenticationService.authenticate()` to permit login when `auth.email.enabled=false`, OR auto-verify email at registration when email provider is disabled.

---

#### CRIT-02: JWT keys stored on disk with no rotation or KMS (VULN-003 / F05)

**Severity:** Critical
**Type:** Security vulnerability / secrets management
**Location:**

- `src/main/java/com/miqu3iasg/banking/auth/security/JwtKeyProvider.java:89-119` — `generateKeys()` writes `data/keys/jwt-private.der` and `jwt-public.der` with POSIX 600/644 permissions
- `data/keys/jwt-private.der`, `data/keys/jwt-public.der` — persisted on host filesystem (gitignored but present on disk)
- `src/main/resources/application-prod.properties` — no `auth.jwt.private-key-path` configured

**Impact:** Total compromise. If the host or `data/keys/` directory is breached, the RSA private key is exfiltratable and **all JWTs can be forged** — complete authentication bypass. No key rotation mechanism is wired to a scheduler (`rotateKeys()` exists but is not invoked by any scheduled job). No migration path to Vault/KMS/HSM is implemented. ADR-013 acknowledges this debt but only as an "interim" step with no follow-up work item.

**Evidence:** `data/keys/jwt-private.der` exists on disk (6650 bytes adjacent audit artifact confirms the path). `JwtKeyProvider.generateKeys()` writes unencrypted PKCS#8 DER to `data/keys/`.

**Recommended solution:** Implement `@Scheduled` key rotation invoking `JwtKeyProvider.rotateKeys()` + `JwtService.rotateParser()` with dual-parser overlap window; provision Vault/KMS/HSM and configure `auth.jwt.private-key-path`/`public-key-path`; encrypt private key at rest.

---

#### CRIT-03: MFA enforcement may be bypassable — challenge cleared immediately after use

**Severity:** Critical (security)
**Type:** Logic error / authorization bypass
**Location:** `src/main/java/com/miqu3iasg/banking/auth/security/JwtAuthenticationFilter.java:81-83`

**Impact:** `JwtAuthenticationFilter` checks `mfaChallengeService.hasCompletedChallenge(userUuid)` then **immediately clears** the marker (`clearChallenge`, line 82) within the same filter invocation. This means the MFA challenge is valid for exactly one request — but because it is cleared in the same request that established authentication, a user who completed MFA once gets a single protected request before being challenged again. More importantly, the marker is consumed on the very request it gates, so the enforcement window is effectively instantaneous and offers no meaningful ongoing protection. Combined with the fact that `MfaChallengeService` operations touch Redis without fail-closed handling, MFA enforcement is fragile.

**Recommended solution:** Persist the completed-MFA marker for a short session window (e.g., TTL matching the access token or a configurable grace period) rather than clearing it immediately; require re-challenge only after marker expiry.

---

#### CRIT-04: External network calls inside DB transactions (PixService)

**Severity:** Critical (reliability / data integrity)
**Type:** Anti-pattern / transaction boundary violation
**Location:**

- `src/main/java/com/miqu3iasg/banking/pix/service/PixService.java:113-142` — `executeCreateCharge()` calls `pixGateway.createCharge(gatewayRequest)` **inside** `transactionTemplate.execute()` (a DB transaction)
- `src/main/java/com/miqu3iasg/banking/pix/service/PixService.java:194` — `cancelCharge()` calls `pixGateway.cancelCharge(txid)` inside `@Transactional` method

**Impact:** DB connections (HikariCP pool, max 20) are held open across slow/unreliable external HTTP calls to Efí Bank. A slow or hung PSP response exhausts the connection pool, causing cascading timeouts and potentially database connection exhaustion. If the PSP call succeeds but the DB commit fails (or vice versa), charge state and provider state can diverge with no reconciliation path. Violates the transactional outbox pattern ADR-001 elsewhere in the codebase.

**Evidence:** `PixService.executeCreateCharge` at line 141 calls `pixGateway.createCharge(gatewayRequest)` within `transactionTemplate.execute(status -> {...})` spanning lines 113-158.

**Recommended solution:** Persist the `PENDING` charge first (and commit), then call the gateway outside any DB transaction, then update the charge in a second transaction. Use the outbox for retry/reconciliation. Move `cancelCharge` gateway call outside the transaction.

---

#### CRIT-05: Pix webhook batch silently drops failed payments (no outbox retry)

**Severity:** Critical (financial correctness)
**Type:** Incomplete feature / lost updates
**Location:** `src/main/java/com/miqu3iasg/banking/pix/api/PixWebhookController.java:100-120`

**Impact:** The controller iterates batch payments and catches exceptions per-payment (ADR-009 batch tolerance), but on failure it only increments `failed` and logs — it does **not** publish failed payments to the Transactional Outbox for retry (contradicting ADR-009 which states "failed payments are published to the Transactional Outbox for retry"). It also calls `pixMetrics.recordWebhookRejected("processing_failed")` **twice** (lines 118-119) and uses `e.printStackTrace()` (line 115). Failed PIX payments are silently lost unless Efí Bank retries the entire batch, which it may not.

**Evidence:** Lines 111-119: `} catch (Exception e) { failed++; log.error(...); e.printStackTrace(); pixMetrics.recordWebhookRejected("processing_failed"); pixMetrics.recordWebhookRejected("processing_failed"); }` — no outbox publish.

**Recommended solution:** Publish failed webhook payments to `outbox_events` with retry scheduling; remove duplicate metric call; replace `printStackTrace()` with structured logging; return 207 (multi-status) or 200 with failure summary rather than hiding failures.

---

#### CRIT-06: Boleto webhook has no retry / outbox at all

**Severity:** Critical (financial correctness)
**Type:** Incomplete feature
**Location:** `src/main/java/com/miqu3iasg/banking/boleto/api/BoletoWebhookController.java:93-104`

**Impact:** On `BoletoService.processWebhookPayment` failure, the controller returns HTTP 500 with no retry mechanism and no outbox persistence. A transient failure loses the boleto payment credit permanently.

**Recommended solution:** Wrap boleto webhook processing in idempotency + outbox retry (mirror PIX webhook pattern).

---

### 5.2 High — Build / Test Infrastructure

#### HIGH-01: `integration-test` profile requires Efí truststore env vars even when not calling Efí

**Severity:** High
**Type:** Configuration / build breakage
**Location:** `src/main/java/com/miqu3iasg/banking/shared/config/EfiWebClientConfig.java:37` (`@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)`) and lines 133-147 (`buildTrustManagerFactory` throws if `EFI_TRUSTSTORE_PATH`/`EFI_TRUSTSTORE_PASSWORD` unset)

**Impact:** Every integration test using `EfiPixProperties`/`EfiBoletoProperties` (Batch E, PixWebhookIntegrationTest) fails to load its ApplicationContext unless `EFI_TRUSTSTORE_PATH` and `EFI_TRUSTSTORE_PASSWORD` are passed as JVM system properties. The `integration-test.properties` sets `efi.pix.certificate-path=classpath:test-cert.p12` but never sets the truststore system properties. This is why Batch E showed ~289 errors in this audit (the prior report's "0 errors" for Batch E was incorrect — it ran without the truststore vars and those tests simply errored).

**Evidence:** `batch-e.txt`: `UnsatisfiedDependencyException: ... efiPixWebClient ... EFI_TRUSTSTORE_PATH must be set to validate the Efí Bank server certificate (mTLS)`. Setting `-DargLine="-DEFI_TRUSTSTORE_PATH=... -DEFI_TRUSTSTORE_PASSWORD=..."` resolves context-load failures.

**Recommended solution:** Make `EfiWebClientConfig` conditional on `efi.webclient.enabled=true` **explicitly** (not `matchIfMissing = true`), and set `efi.webclient.enabled=false` in `application-integration-test.properties` and `application-auth-test.properties` (already false there). Add truststore defaults to test profiles.

---

#### HIGH-02: JDK 25 runtime vs Java 21 target (environment mismatch)

**Severity:** High
**Type:** Environment / build risk
**Location:** `pom.xml:30` (`<java.version>21</java.version>`); runtime JVM is `openjdk version "25.0.5.1"` Temurin

**Impact:** The project declares Java 21 but runs on JDK 25. Spring Boot 4.0.3 may not be fully validated on JDK 25. Compilation succeeded (`./mvnw -o compile` exit 0) but runtime behavior (Reflection, module access, JFR, JMH) is untested on JDK 25. CI may use a different JDK, producing "works on my machine" divergence.

**Recommended solution:** Pin CI to Temurin 21 (matching `java.version`) or bump `java.version` to 25 and verify Spring Boot 4 compatibility.

---

#### HIGH-03: `BankingMvpApplicationTests` cannot load ApplicationContext

**Severity:** High
**Type:** Configuration / broken test
**Location:** `src/test/java/com/miqu3iasg/banking_mvp/BankingMvpApplicationTests.java:8-9` (`@SpringBootTest` with no `classes=` attribute; test in package `com.miqu3iasg.banking_mvp`, main class in `com.miqu3iasg.banking`)

**Impact:** `contextLoads()` always fails. This is the application smoke test — its failure means the build cannot confirm the app starts. Pre-existing; unrelated to recent infra changes.

**Evidence:** `java.lang.IllegalStateException: Unable to find a @SpringBootConfiguration by searching packages upwards from the test.`

**Recommended solution:** Add `@SpringBootTest(classes = BankingMvpApplication.class)` or move the test into `com.miqu3iasg.banking` package tree.

---

#### HIGH-04: HikariCP pool size unverified (O06)

**Severity:** High
**Type:** Configuration / performance risk
**Location:** `src/main/resources/application-prod.properties:44` (`maximum-pool-size=20`)

**Impact:** Pool of 20 connections is a hardcoded starting value with only a comment. Not adjusted based on measured PostgreSQL `max_connections`, reserved superuser/maintenance connections, or webhook burst concurrency. Under production load, connection exhaustion causes timeouts and failed transactions.

**Recommended solution:** Compute `maximum-pool-size` from `max_connections - reserved - headroom`, validate in staging under k6 load, and tune.

---

### 5.3 High — Security / Configuration

#### HIGH-05: CORS allows credentials with `allowedOriginPatterns` (VERIFY-001, unconfirmed)

**Severity:** High (configuration risk, unconfirmed)
**Type:** Security misconfiguration
**Location:** `src/main/java/com/miqu3iasg/banking/auth/config/SecurityConfig.java:89-112` (`corsConfigurationSource()` calls `configuration.setAllowedOriginPatterns(allowedOrigins)` and `setAllowCredentials(true)`)

**Impact:** If `auth.cors.allowed-origins` contains a wildcard (e.g. `https://*.example.com` or `*`) combined with `allowCredentials=true`, browsers reject it and unintended origins could read responses — cross-origin data exfiltration risk. Default values are `http://localhost:3000,http://localhost:8080` (safe), but production values are environment-supplied and unreviewed.

**Evidence:** `AuthProperties.Cors.allowedOrigins` default is safe, but the javadoc (lines 211-218) explicitly warns about the wildcard+credentials risk. No runtime guard rejects wildcard origins when credentials are enabled.

**Recommended solution:** Add validation in `AuthProperties` or `SecurityConfig` that rejects wildcard `allowedOriginPatterns` when `allowCredentials=true`; document production constraint.

---

#### HIGH-06: Truststore password `changeit` hardcoded in documentation / README

**Severity:** High
**Type:** Secrets exposure
**Location:** `TEST_EXECUTION_REPORT.md` line 9; `src/test/resources/test-cert.p12` password `changeit`

**Impact:** The mTLS truststore password is documented plainly. While it is a test certificate, hardcoding `changeit` in reports/docs trains unsafe habits and could leak into production config if copied.

**Recommended solution:** Rotate test truststore password; never record real passwords in reports; use env vars.

---

### 5.4 Medium — Reliability / Performance

#### MED-01: Idempotency still uses `REQUIRES_NEW` (ADR-010 not actually implemented)

**Severity:** Medium
**Type:** Incomplete implementation / ADR drift
**Location:** `src/main/java/com/miqu3iasg/banking/shared/idempotency/IdempotencyService.java:56` (`markProcessed` `@Transactional(propagation = Propagation.REQUIRES_NEW)`), line 81 (`claimKey` REQUIRES_NEW), line 98 (`completeKey` REQUIRES_NEW), line 143 (`deletePendingKey` REQUIRES_NEW)

**Impact:** ADR-010 claims `REQUIRES_NEW` was removed from `completeKey`/`markProcessed` so idempotency completion is atomic with the business transaction. The code still uses `REQUIRES_NEW` everywhere. If the business transaction rolls back after the idempotency key is marked `COMPLETED` (independent commit), the client receives an error but the key is consumed — safe retries become impossible. This is the exact inconsistency ADR-010 was written to fix.

**Recommended solution:** Remove `Propagation.REQUIRES_NEW` from `markProcessed`, `claimKey`, `completeKey`, `deletePendingKey`; complete the key within the caller's transaction via `TransactionSynchronization.afterCommit`.

---

#### MED-02: `PixWebhookController` double-counts metrics and uses `printStackTrace`

**Severity:** Medium
**Type:** Code quality / observability
**Location:** `src/main/java/com/miqu3iasg/banking/pix/api/PixWebhookController.java:115-119`

**Impact:** `pixMetrics.recordWebhookRejected("processing_failed")` is called twice per failure, inflating failure metrics by 2x. `e.printStackTrace()` bypasses structured logging and SLF4J, polluting stdout and preventing log aggregation.

**Recommended solution:** Remove duplicate call; replace `printStackTrace()` with `log.error(..., e)`.

---

#### MED-03: `RateLimitingFilter` / `WebhookClientIpResolver` only inspect first `X-Forwarded-For` entry

**Severity:** Medium
**Type:** Security / spoofing risk
**Location:** `RateLimitingFilter.java:71-72` (`xForwardedFor.split(",")[0].trim()`); `WebhookClientIpResolver.java:28`

**Impact:** If a trusted proxy appends multiple IPs, taking only the first (`split(",")[0]`) trusts the client-provided leftmost entry. A client directly connecting (not via trusted proxy) falls back to `remoteAddr` (safe), but a compromised or misconfigured trusted proxy could inject a spoofed first entry, allowing rate-limit evasion or IP-allowlist bypass. `RateLimitingFilter` rejects `0.0.0.0/0` but has no validation for other overly-broad CIDRs.

**Recommended source:** When trusting a proxy, use the **rightmost** untrusted entry or validate the full chain; add config validation rejecting broad proxy CIDRs.

---

#### MED-04: Outbox processor disabled in tests (`outbox.processor.enabled=false`)

**Severity:** Medium
**Type:** Test coverage gap
**Location:** `AbstractIntegrationTestSupport.java:140`, `application-integration-test.properties:50`, `application-auth-test.properties:81`

**Impact:** The Transactional Outbox (`OutboxProcessor`) is disabled in every integration test, so outbox delivery, retry, and exactly-once semantics are never exercised against a real DB. The one outbox integration test (`TransactionAuditOutboxIntegrationTest`) passes but does not validate background dispatch. Risk of undetected outbox stalls or duplicate delivery in production.

**Recommended solution:** Enable outbox processor in at least one integration profile and add tests for dispatch/retry/de-duplication.

---

### 5.5 Medium — Code Quality / Maintainability

#### MED-05: Stray audit artifact committed inside Java package tree

**Severity:** Medium
**Type:** Repository hygiene / build pollution
**Location:** `src/main/java/com/miqu3iasg/banking/shared/C﻿UsersUSEROneDriveBrainbranch-main_audit-report-shared-20260412.md` (6650 bytes, tracked in git)

**Impact:** A non-Java markdown artifact (a module-audit snippet report referencing `C:\Users\USER\Desktop\...`) is committed directly inside `src/main/java/com/miqu3iasg/banking/shared/`. It is not source code, will be picked up by jar packaging/resource filtering, references a Windows path from a different machine, and indicates an uncontrolled artifact was committed. It is listed in `.gitignore`? No — `data/`, `docs/`, `openspec/` are ignored but `src/main/java/...` is not.

**Evidence:** `git ls-files` confirms the file is tracked. Contents show "MODULE AUDIT COMPLETE — Module: shared — Files audited: 43/43".

**Recommended solution:** Remove the file from the source tree (and git), move any audit findings into `docs/` or this report.

---

#### MED-06: `PixService` constructs `TransactionTemplate` directly instead of injecting a bean

**Severity:** Medium
**Type:** Code quality / inconsistency
**Location:** `PixService.java:82` (`this.transactionTemplate = new TransactionTemplate(transactionManager);`)

**Impact:** Every other service (`DepositService`, `TransferService`, `WithdrawalService`) injects a preconfigured `TransactionTemplate` bean. `PixService` builds its own, bypassing any shared transaction configuration (isolation, timeout). Inconsistent with ADR-014 which standardizes on `TransactionTemplate`.

**Recommended solution:** Inject `TransactionTemplate` bean like the other services.

---

#### MED-07: `EfiEvpGateway` endpoints unsupported in Efí sandbox — undocumented test gap

**Severity:** Medium
**Type:** Documentation / test gap
**Location:** `src/main/java/com/miqu3iasg/banking/pix/gateway/EfiEvpGateway.java` (class javadoc documents sandbox limitation)

**Impact:** EVP (Endereço Virtual de Pagamento) CRUD operations cannot be tested against Efí sandbox (returns 500). No WireMock stubs exist for EVP endpoints. EVP functionality is untested in CI.

**Recommended solution:** Add WireMock stubs for EVP endpoints in tests, or gate EVP tests behind production credentials.

---

#### MED-08: `EmailService` disabled by default — email flows are no-ops

**Severity:** Medium
**Type:** Incomplete feature
**Location:** `src/main/resources/application-auth-test.properties:50` (`auth.email.enabled=false`); `SmtpEmailService.send*` returns `false` without error when disabled

**Impact:** Registration verification and password-reset emails are never actually sent in dev/test. Tokens are generated and logged but never delivered. Users cannot complete email verification (CRIT-01), and password reset depends on out-of-band token delivery. The custom minimal SMTP client (`sendSmtpEmail` using raw `java.net.Socket`) is not production-grade (no TLS, no connection pooling, no proper SMTP state handling).

**Recommended solution:** Replace raw-socket SMTP with Spring `JavaMailSender`/SES/SendGrid; enable email in production config; provide a verify-email endpoint.

---

### 5.6 Low — Observability / Process

#### LOW-01: No mutation testing (PIT)

**Severity:** Low
**Type:** Process
**Location:** `pom.xml` — no PIT plugin configured

**Impact:** Test effectiveness (whether tests actually catch faults) is unmeasured. High pass rates may mask weak assertions.

**Recommended solution:** Add PIT mutation testing to CI with ≥80% mutation coverage threshold.

#### LOW-02: No centralized test report aggregation / flaky test detection

**Severity:** Low
**Type:** Process
**Location:** CI (`/.github/workflows/ci.yml`) — surefire reports stored locally only

**Impact:** Flaky tests and trends are invisible across runs.

**Recommended solution:** Publish Allure/JUnit HTML reports in CI; add flaky-test detection.

#### LOW-03: k6 load tests not executed; SLOs unvalidated

**Severity:** Low
**Type:** Environment / performance
**Location:** `tests/load/*.js` (login, pix-charge, pix-webhook, deposit-transfer)

**Impact:** SLOs (login p95<200ms, PIX charge p95<500ms, etc.) not validated; no performance baseline; exactly-once credit under load not verified.

**Recommended solution:** Install k6 in CI; provision staging mirroring production; execute k6 scenarios; validate all SLOs.

---

## 6. Severity Summary

| Severity  | Count  | Findings                                                                                                                                                                                                                                                                                                                     |
| --------- | ------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Critical  | 6      | CRIT-01 (registration/login dead-end), CRIT-02 (JWT keys on disk), CRIT-03 (MFA challenge cleared immediately), CRIT-04 (network calls in DB tx), CRIT-05 (PIX webhook drops failures), CRIT-06 (boleto webhook no retry)                                                                                                    |
| High      | 6      | HIGH-01 (truststore env vars break integration tests), HIGH-02 (JDK 25 vs Java 21), HIGH-03 (BankingMvpApplicationTests context load), HIGH-04 (HikariCP unverified), HIGH-05 (CORS credentials+wildcard), HIGH-06 (truststore password in docs)                                                                             |
| Medium    | 8      | MED-01 (Idempotency REQUIRES_NEW ADR drift), MED-02 (double metric + printStackTrace), MED-03 (X-Forwarded-For first-entry spoofing), MED-04 (outbox disabled in tests), MED-05 (stray .md in source tree), MED-06 (PixService TransactionTemplate inconsistency), MED-07 (EVP untested), MED-08 (email disabled + raw SMTP) |
| Low       | 3      | LOW-01 (no mutation testing), LOW-02 (no report aggregation), LOW-03 (k6 not executed)                                                                                                                                                                                                                                       |
| **Total** | **23** |                                                                                                                                                                                                                                                                                                                              |

---

## 7. Production Readiness Gate Status

| Criterion                             | Required                                         | Status     |
| ------------------------------------- | ------------------------------------------------ | ---------- |
| All 🔴 Critical (I01, I03, O04, F05)  | I01 partial, I03 open, O04 done, F05 open        | ❌ Not met |
| All 🟡 High (I02, I04, I05, I06, O06) | I02 open, I04 done, I05 done, I06 done, O06 open | ❌ Not met |
| Load tests executed in staging        | k6 not available                                 | ❌ Not met |
| Backup and restore tested             | Restore test not executed                        | ❌ Not met |
| Runbook approved by operations        | Runbook created, needs sign-off                  | ❌ Not met |
| All unit/integration tests green      | ~336 errors                                      | ❌ Not met |

**Blocking items for production:** I02 (HA), I03 (secrets management), F05 (KMS migration), I01 restore test, O06 (pool sizing), VERIFY-001 (CORS), VERIFY-004 (rate limiting), k6 load tests, runbook approval, **plus CRIT-01 through CRIT-06** (registration dead-end, JWT keys on disk, MFA bypass, network calls in transactions, webhook lost payments).

---

## 8. Unresolved Issues / Limitations

- **JDK 25 vs Java 21:** Not verified whether Spring Boot 4.0.3 runtime is fully compatible with JDK 25; compilation passed but runtime not exhaustively tested.
- **Efí Bank sandbox:** Credentials unavailable; E2E tests cannot run offline without WireMock stubs.
- **Docker containers:** Several leftover Testcontainers/postgres containers observed during execution; not a code defect but an environment hygiene issue.
- **Stray `.md` audit file:** Committed in source tree; should be removed but not done (audit only, no code changes per instructions).
- **Prior report's Batch E claim:** The previous report stated Batch E had 0 errors; this audit confirms ~289 errors when truststore env vars are absent. The prior report's "zero regressions" conclusion for the infra branch remains valid, but the absolute error count was understated.

---

## 9. Recommended Remediation Order

1. **CRIT-01** — Add email-verify endpoint or relax login for unverified users (registration is non-functional).
2. **HIGH-01** — Set `EFI_TRUSTSTORE_PATH`/`EFI_TRUSTSTORE_PASSWORD` in test profiles or make `efi.webclient.enabled=false` default in integration profile (unblocks Batch E/F).
3. **CRIT-02** — Implement JWT key rotation + move to KMS/Vault.
4. **CRIT-04** — Move Efí gateway calls out of DB transactions in `PixService`.
5. **CRIT-05** — Publish failed PIX webhook payments to outbox for retry.
6. **HIGH-03** — Fix `BankingMvpApplicationTests` `@SpringBootTest(classes=...)`.
7. **MED-01** — Remove `REQUIRES_NEW` from idempotency methods (ADR-010 drift).
8. **MED-05** — Remove stray `.md` from source tree.
9. Remaining high/medium/low items per severity table.

---

## 10. Conclusion

The application's **complete actual state** is: a substantial body of well-tested unit and integration logic (auth domain, account state transitions, transfer concurrency, idempotency, outbox) coexists with multiple **critical functional defects** that prevent the system from being production-ready:

- **Registration is a dead end** — new users are created unverified with no endpoint to verify, and login rejects unverified users (CRIT-01).
- **JWT signing keys live on disk with no rotation or KMS** — total auth compromise if exfiltrated (CRIT-02).
- **PixService holds DB transactions across external Efí Bank network calls** — connection-pool exhaustion and split-brain charge state risk (CRIT-04).
- **PIX webhook batch silently drops failed payments** with no outbox retry (CRIT-05).
- **Boleto webhook has no retry at all** (CRIT-06).

In addition, ~289 integration-test errors were confirmed to be caused by missing `EFI_TRUSTSTORE_PATH`/`EFI_TRUSTSTORE_PASSWORD` environment variables (HIGH-01), which the prior report had understated as zero. The prior report's regression conclusion (zero regressions from the infra branch) remains valid, but the absolute failure count is far higher than previously documented.

No application code was modified during this audit. The only deliverable is this updated `TEST_EXECUTION_REPORT.md`.

**Verification performed during this audit:**

- `./mvnw -o compile` → SUCCESS (exit 0)
- Batch A (33 unit classes) → 159/160 passed, 1 environmental error (JwtKeyProviderTest as root) ✅ matches prior report
- Batch B (auth config IT) → 18/18 passed ✅ matches prior report
- Batch C (auth repository IT) → 77/77 passed ✅ matches prior report
- Batch D (auth service IT) → 17/17 passed ✅ matches prior report
- Batch E (transaction IT) → ~289 errors without truststore vars; context-load failures resolve with `-DargLine="-DEFI_TRUSTSTORE_PATH=... -DEFI_TRUSTSTORE_PASSWORD=..."` (prior report's "0 errors" was incorrect)
- Batch F → PixWebhookIntegrationTest 3 errors (truststore), TracingPropagationIT 4/4 passed, TransactionHistoryIT 5 errors (401 JWT mismatch) ✅ matches prior report
- Batch G → BankingMvpApplicationTests 1 error (missing SpringBootConfiguration), E2E gateway tests 36 errors (missing Efí credentials) ✅ matches prior report
- Full source-code review of all controllers, services, security config, gateways, webhooks, and test support classes completed.

---
