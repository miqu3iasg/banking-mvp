# Independent Repository Audit — Pending Items

**Repository:** banking-mvp
**Branch:** `feat/codebase-standards-migration`
**Date:** 2026-12-02
**Environment:** JDK 21 (build), JDK 25 (runtime), Docker + Docker Compose available

---

## Resolved (was broken, now fixed)

The following items were identified in the prior audit and have been resolved:

| Item | Status |
|------|--------|
| Checkstyle violations | **0 violations** (was 1,147) |
| Spotless formatting | **PASS** |
| PMD | **PASS** |
| Maven compilation | **PASS** (JDK 21) |
| PixService duplicate-constructor | Fixed — removed redundant `@RequiredArgsConstructor` |
| AvoidStarImport | **0 violations** (was 83) |
| VisibilityModifier | **0 violations** (was 28) |
| NPathComplexity | **0 violations** (was 4) |
| ParameterNumber | **0 violations** (was 1) |
| JavadocMethod | **0 violations** |
| HiddenField | **0 violations** |
| DeclarationOrder | **0 violations** |
| JavadocType | **0 violations** |
| EmptyLineSeparator | **0 violations** |
| ConstantName | **0 violations** |
| JavadocStyle | **0 violations** |
| FinalClass | **0 violations** |
| BankingMvpApplicationTests `@SpringBootConfiguration` | Fixed — explicit `classes = BankingMvpApplication.class` |

---

## Pending Items (still unresolved)

### 1. BankingMvpApplicationTests — schema validation failure

**File:** `src/test/java/com/miqu3iasg/banking_mvp/BankingMvpApplicationTests.java`

**Error:** `Schema validation: missing column [created_by] in table [accounts]`

**Root cause:** The `Account` entity has a `createdBy` field mapped to a `created_by` column, but the Flyway-managed schema does not include that column. The application context cannot load because Hibernate schema validation fails.

**Status:** NOT RESOLVED — requires either a Flyway migration to add the `created_by` column to the `accounts` table, or removal/adjustment of the entity field.

---

### 2. SpotBugs / FindSecBugs — environmental blocker

**Root cause:** Groovy 2.5.7 is incompatible with the JDK 21 build runtime:
`Could not initialize class org.codehaus.groovy.vmplugin.v7.Java7`

**Status:** NOT RESOLVED — SpotBugs cannot run locally. Per the README, it is verified under JDK 21 in CI. This is an environmental limitation, not a code defect.

---

### 3. PixWebhookIntegrationTest — rate-limit test isolation (3 tests, all fail)

**File:** `src/test/java/com/miqu3iasg/banking/pix/api/PixWebhookIntegrationTest.java`

**Error:** `HTTP 429 TOO_MANY_REQUESTS`

**Root cause:** Multiple test methods share a rate-limit key (`VALID_IP`) within one application context. The general rate limit is 100 requests/minute, and test methods consume it faster than it resets.

**Status:** NOT RESOLVED — requires test isolation (unique rate-limit keys per test method) or test cleanup between methods. This is a test-isolation issue, not a business-logic regression.

---

### 4. BoletoWebhookIntegrationTest — rate-limit test isolation (3 tests, all fail)

**File:** `src/test/java/com/miqu3iasg/banking/boleto/api/BoletoWebhookIntegrationTest.java`

**Error:** `HTTP 429 TOO_MANY_REQUESTS`

**Root cause:** Same rate-limit key sharing issue as PixWebhookIntegrationTest.

**Status:** NOT RESOLVED — same root cause as #3.

---

### 5. E2E tests — EfI Bank credentials not available (36 tests)

**Files:**
- `src/test/java/com/miqu3iasg/banking_mvp/efi/pix/gateway/EfiPixGatewayE2eTest.java`
- `src/test/java/com/miqu3iasg/banking_mvp/efi/pix/gateway/EfiAuthGatewayE2eTest.java`
- `src/test/java/com/miqu3iasg/banking_mvp/efi/boleto/EfiBoletoGatewayE2eTest.java`

**Root cause:** E2E tests require real EfI Bank sandbox credentials (API credentials + mTLS certificates). No credentials are available in this environment.

**Status:** NOT RESOLVED — credential-gated. Cannot execute without EfI Bank sandbox credentials.

---

### 6. Opt-in quality tools — not executed

The following tools are declared in `pom.xml` profiles but were not executed:

| Tool | Profile | Reason |
|------|---------|--------|
| JaCoCo coverage | `coverage` | Opt-in; requires coverage threshold configuration |
| PIT mutation testing | `pitest` | Opt-in; requires mutation test configuration |
| Revapi API compatibility | `revapi` | Opt-in; requires API baseline |
| OWASP Dependency-Check | `security` | Opt-in; requires vulnerability database |
| CycloneDX SBOM | `security` | Opt-in; requires external tool |
| SonarQube Quality Gate | `sonar` | Opt-in; requires SonarQube server |

**Status:** NOT RESOLVED — these are opt-in quality gates documented in `README.md` as report-only.

---

## Summary

| Category | Count |
|----------|-------|
| Checkstyle violations | **0** |
| Spotless violations | **0** |
| PMD violations | **0** |
| Compilation errors | **0** |
| Pending items | **6** |

No quality validation was weakened; no new suppressions or exclusions were introduced; no findings were concealed. All corrections were made to the underlying code.
