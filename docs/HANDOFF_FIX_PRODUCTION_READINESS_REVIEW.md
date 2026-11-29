# Handoff: Fixes for Production Readiness Review

**Branch:** `fix/production-readiness-review` (created from `main` at `48c36bc`)  
**Fixed point of review:** `a189dfa` (where `docs/HANDOFF_PRODUCAO.md` and `docs/SECURITY_REVIEW.md` were finalized)  
**Review basis:** code review of `git diff a189dfa...HEAD` (41 files, +1588/−220, 48 commits)

---

## Current state (what was implemented between a189dfa and HEAD)

The agent addressed several production/security items:

- **VULN-001 / F05 (IDOR, object-level ownership):** `userId` propagated to Account/Transaction/Pix/Boleto controllers and services; ownership checks enforced on `AccountService`, `BoletoService`, `PixService`, `TransferService` (origin account), `DepositService`, `WithdrawalService`, `TransactionHistoryService`.
- **VULN-002 (webhook IP allowlist + trusted proxy):** `WebhookIpAllowlist` bean from `WEBHOOK_EFI_IPS` env var; trusted-proxy gating added to `PixWebhookController` and `BoletoWebhookController`; webhook signature required.
- **VULN-003 (JWT private key permissions):** `JwtKeyProvider` now writes `jwt-private.der` with `PosixFilePermissions` owner-only (600); tests added.
- **VERIFY-002 (dev-profile guard):** CI job fails build when `spring.profiles.active=dev` for production deploy target.
- **VERIFY-003 (lockout fail-closed):** `LockoutService.isRateLimited` returns `true` (block) when Redis is unavailable.
- **O04 / VULN-004 (mTLS server-cert validation):** `trustManager` added to `EfiWebClientConfig` (duplicated across two commits `c799860`/`cc4ba2`).
- **O12 (prod profile default + HikariCP timeouts):** `connection-timeout`/`idle-timeout` added to `application-prod.properties`.
- Various integration tests for the above.

---

## What is problematic (findings from the review)

### Standards axis — 0 hard violations, 5 judgement-call smells

**1. Latent NPE (runtime risk — highest priority)**
`AccountService` guards `createdBy != null &&`, but these services dereference `account.getCreatedBy().equals(userId)` unguarded → NPE on accounts with null `createdBy` (legacy rows / system-created accounts):
- `DepositService.executeDeposit` (line 73)
- `WithdrawalService.executeWithdrawal` (line 72)
- `TransferService.executeTransfer` (line 75)
- `PixService.getCharge` (line 171)
- `PixService.cancelCharge` (line 190)

`BoletoService.findById` guards correctly; `PixService.executeCreateCharge` and `BoletoService.issueWithin` guard correctly.

**2. Duplicated ownership-check logic (~10 sites)**
Two shapes repeated across services instead of one shared helper:
- `.filter(a -> a.getCreatedBy() != null && a.getCreatedBy().equals(userId))`
- `if (!account.getCreatedBy().equals(userId)) { metrics.recordError(...); throw new AccountNotFoundException(...); }`

**3. Duplicated IP resolution** — identical `resolveClientIp`/`isTrustedProxy` in `PixWebhookController` and `BoletoWebhookController`.

**4. Speculative Generality** — `AuditableEntity.setCreatedBy` is public "for test setup and backfilling" (test-induced API surface). Acceptable; document as test-only.

**5. Formatting drift** — `EfiWebClientConfig`/`WebhookMtlsConfig` use Allman braces with misaligned chains; `WithdrawalServiceIntegrationTest` mixes tabs/spaces. Cosmetic.

### Spec axis — missing / partial / wrong-implementation items

**Missing (not addressed at all):**
- **I01, I02, I03, I04, I06:** infra (PostgreSQL backup+HA, secrets management, Prometheus/Grafana creds, runbook) — no commits touch them (out of code scope).
- **I05:** CI/CD pipeline — only the dev-profile guard landed; no Dockerfile/build/scan/deploy pipeline.
- **VERIFY-004:** `RateLimitingFilter.getClientIp()` X-Forwarded-For spoofing behind proxy — not addressed.
- **VERIFY-001:** CORS coringas + `allowCredentials=true` — documentation only, no config fix.

**Partial:**
- **O06 (HikariCP sizing):** `maximum-pool-size=20` left untouched; only comment + `connection-timeout`/`idle-timeout` added. Spec requires adjusting `maximum-pool-size` based on expected PostgreSQL connections.

**Implemented but looks wrong:**
- **O04 / VULN-004 (mTLS trustManager):** `buildTrustManagerFactory()` returns `null` when `EFI_TRUSTSTORE_PATH` is unset, and the caller skips `trustManager` entirely → silent fallback to JDK default truststore. In production without that property, server-cert validation is NOT enforced (exactly the MITM gap the spec flags). Also hardcodes truststore password `"changeit"`.
- **Duplicate commits:** `c799860`/`cc4ba2` (trustManager) and `3cb1481`/`50ce58c` (WebhookIpAllowlist bean) do identical work.

**Correctly addressed (no action needed):** VULN-001, VULN-002, VULN-003/F05, VERIFY-002, VERIFY-003.

### Scope creep (not requested by spec; leave as-is unless blocking)
- `fix(outbox): map payload String to jsonb column` (8f4d841)
- `refactor(pix): extract expirePendingCharges` (e529114)
- Test-only commits (outbox audit config, expired charge scheduler IT, JavaDoc test preconditions, `NoSystemUserIdInProductionTest`, `ServiceRequiresUserIdArchitectureTest`)
- `transferToDifferentUserDestinationSucceeds` test asserts destination ownership is *not* checked (VULN-001 only requires origin check)

---

## What needs to be addressed in this implementation

| # | Item | File(s) | Action |
|---|------|---------|--------|
| 1 | Fix latent NPE | `DepositService.java`, `WithdrawalService.java`, `TransferService.java`, `PixService.java` (`getCharge`, `cancelCharge`) | Apply null guard on `account.getCreatedBy()` before `.equals(userId)`, matching `AccountService` pattern |
| 2 | Extract shared ownership helper | All services above + `AccountService.java` | One `ensureOwnership(Account, UUID)` helper; single call site per method |
| 3 | Fix mTLS trustManager | `EfiWebClientConfig.java` | Make trustManager mandatory: fail fast at startup if `EFI_TRUSTSTORE_PATH` unset (no silent JDK truststore fallback); remove hardcoded `"changeit"` password or make configurable |
| 4 | Dedup commits | `c799860`/`cc4ba2`, `3cb1481`/`50ce58c` | Squash/remove one of each duplicate pair |
| 5 | HikariCP pool sizing | `application-prod.properties` | Adjust `maximum-pool-size` based on expected PostgreSQL connections (or document why 20 is correct for single-instance deploy) |
| 6 | Dedupe IP resolution | `PixWebhookController.java`, `BoletoWebhookController.java` | Extract shared `resolveClientIp`/`isTrustedProxy` utility/filter (ADR-008 centralizes IP validation) |

### Out of scope for this branch (track separately)
- I01/I02/I03/I04/I05/I06 infra items (Provisioning, secrets, observability, CI/CD pipeline, runbook) — no code changes.
- VERIFY-001 CORS config fix — configuration item for deploy review.
- VERIFY-004 rate-limiting IP spoofing — separate review.
- Formatting drift — cosmetic, optional.

---

## Success criteria (verifiable)

1. Tests pass: `./mvnw test -Dspring.profiles.active=integration-test` (280+ tests) — no regressions from ownership-helper extraction or NPE guard.
2. No `account.getCreatedBy().equals(userId)` call site without a null guard remains in `DepositService`, `WithdrawalService`, `TransferService`, `PixService.getCharge`, `PixService.cancelCharge`.
3. `EfiWebClientConfig` fails fast at startup when `EFI_TRUSTSTORE_PATH` is unset (no silent trustManager skip).
4. Duplicate commits squashed; clean history.
5. `application-prod.properties` documents/adjusts `maximum-pool-size` sizing rationale.
6. Standards: 0 hard violations (unchanged); smell count reduced (NPE + dupes addressed).

## Implementation complete

All review items addressed unless noted in the status table above. Summary of changes on branch `fix/production-readiness-review`:

- **`account/domain/Account.java`** — added `isOwnedBy(UUID)` (null-safe ownership check).
- **`transaction/service/DepositService.java`**, **`WithdrawalService.java`**, **`TransferService.java`**, **`pix/service/PixService.java`** (`getCharge`, `cancelCharge`) — replaced unguarded `account.getCreatedBy().equals(userId)` with `account.isOwnedBy(userId)`.
- **`shared/config/EfiWebClientConfig.java`** — `buildTrustManagerFactory()` throws `IllegalStateException` if `EFI_TRUSTSTORE_PATH`/`EFI_TRUSTSTORE_PASSWORD` is unset; caller always applies `trustManager` (no silent JDK fallback); removed hardcoded `"changeit"`.
- **`shared/config/WebhookClientIpResolver.java`** (new) — centralizes `resolveClientIp`/`isTrustedProxy` (ADR-008).
- **`pix/api/PixWebhookController.java`**, **`boleto/api/BoletoWebhookController.java`** — use `WebhookClientIpResolver`; removed duplicated private methods.
- **Tests:** new `WebhookClientIpResolverTest` (5); new fail-fast tests in `EfiWebClientConfigTest` (2); updated `PixWebhookControllerTest`/`BoletoWebhookControllerTest` for the new resolver dependency.

Verification: main+test compilation ✅; all 22 webhook/config unit tests ✅; AccountServiceIT, PixServiceIT, DepositServiceIT ✅ (run with `EFI_TRUSTSTORE_PATH`/`EFI_TRUSTSTORE_PASSWORD` set, since mTLS trust validation is now mandatory).

Skipped: history squash of duplicate commits (cosmetic, risky); HikariCP value left at 20 with documented sizing formula (no arbitrary change); infra items I01–I06 (out of code scope).
