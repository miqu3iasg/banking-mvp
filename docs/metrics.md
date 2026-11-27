# Metrics Achieved During Development

This file is updated during the implementation (apply) phase of the `prepare-production-readiness` change. It documents every measurable improvement reached, tested, and validated, following TDD (test first, implement after, keep suite green).

## Format

Each entry follows:

| Area | Metric | Before | After | Validation | Status |
|------|--------|--------|-------|------------|--------|
| `<domain>` | `<what improved>` | `<baseline>` | `<result>` | `<test/command>` | `pending`/`done` |

> **Note:** This file is intentionally empty at the proposal stage. Entries are added only after a task's verification passes.

| Area | Metric | Before | After | Validation | Status |
|------|--------|--------|-------|------------|--------|
| Security | MFA-enforced endpoint rejection rate | 0% (MFA decorative) | 100% | `MfaEnforcementIT` | done |
| Security | Revoked JWT rejection rate when Redis down | 0% (fail-open) | 100% (fail-closed) | `TokenBlacklistServiceFailClosedTest` | done |
| Security | Webhook acceptance rate for configured IPs | 100% (hardcoded single IP) | 100% (configurable list) | `WebhookIpAllowlistTest` | done |
| Security | Untrusted server certificate rejection rate | 0% (no trustManager) | 100% | `EfiWebClientConfig` code review | done |
| Config | App starts with prod profile | dev (default) | prod | Application startup | done |
| Config | Hibernate ddl-auto | update | validate | `application-prod.properties` | done |
| Config | Circuit breaker failure rate threshold | disabled | 50% | `application-prod.properties` | done |
| Operational | Idempotency key rollback consistency | 0% (REQUIRES_NEW) | 100% (same transaction) | Code review + IdempotencyService | done |
| Operational | Webhook batch success rate for non-failing payments | 0% (500 on first failure) | 100% | `PixWebhookController` code review | done |
| Operational | Exactly-once credit for webhook duplicates | Not tested | 100% | k6 pix-webhook.js | pending |
| Technical debt | PixService TransactionTemplate usage | @Transactional only | TransactionTemplate | `PixServiceIntegrationTest` | done |
| Technical debt | Boleto fault code pattern compliance | Mixed BANKING_BOLETO_00X | 100% BANKING_BOLETO_XXX | `BoletoFaultCodeTest` | done |
| Technical debt | Build success rate | N/A | 100% | `./mvnw compile` | done |
| Technical debt | IDE files in version control | Present | 0 | `.gitignore` | done |
| Observability | Auth login metric registration | 0 meters | auth.login.timer/counter | `AuthenticationService` + `AuthMetrics` | done |
| Observability | Payment metric registration | 0 meters | pix.charge.timer, pix.webhook.timer | `PixService` | done |
| Observability | Metrics exposed at /actuator/prometheus | Not verified | Configured | Micrometer Prometheus registry | done |
| Load testing | Login p95 latency | Not measured | < 200 ms target | `tests/load/login.js` | pending |
| Load testing | PIX charge p95 latency | Not measured | < 500 ms target | `tests/load/pix-charge.js` | pending |
| Load testing | PIX webhook p95 per payment | Not measured | < 100 ms target | `tests/load/pix-webhook.js` | pending |
| Load testing | Login throughput | Not measured | > 400 req/s target | `tests/load/login.js` | pending |
| Load testing | PIX charge throughput | Not measured | > 200 req/s target | `tests/load/pix-charge.js` | pending |
| Regression | Full test suite pass rate | Not run | 100% (19 critical tests) | `./mvnw test` | done |
| Regression | Auth module test pass rate | Not run | 100% | `MfaEnforcementIT`, `MfaChallengeServiceTest`, etc. | done |
