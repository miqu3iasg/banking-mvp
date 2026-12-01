# Create-change workflow — banking-mvp

This document describes the mandatory end-to-end flow for every change or new feature in **banking-mvp**, from the first test to the merged pull request. It combines the TDD practice, coding standards, commit discipline, and pull request process into a single repeatable sequence.

All documents in this repository are written in **English**, and all production code (identifiers, comments, JavaDocs, commit messages, ADRs) must be in **English**.

---

## Overview of the flow

```text
1. TDD (test first)  →  2. Implementation  →  3. JavaDoc documentation
                                                              ↓
                                                        4. Commit (hunks)
                                                              ↓
                                                        5. Pull request
```

---

## Phase 1 — TDD: test first, build later

The main approach for new features is **TDD**. No production code is written before a failing test exists.

### 1.1 Write the failing test

- Create a test that expresses the next behavior precisely.
- The test must be **intentional**: it verifies something that can be broken, or behavior that is still little-known. Never write a test that merely asserts a tautology or that cannot fail.
- Simulate the production environment as much as possible, within project limitations:
  - Integration tests use Testcontainers with PostgreSQL 17 and Redis 7 (the real databases, not in-memory substitutes).
  - Tests that touch payment flows use WireMock to simulate Efí Bank responses realistically.
  - Do not use `Thread.sleep` for synchronization; use Awaitility when waiting for an asynchronous condition.
- Run the test and confirm it fails **for the right reason** (missing behavior, not a broken test setup).

### 1.2 Define the expected behavior

Before writing implementation, clarify:

- What the happy path produces.
- What error conditions look like and which `FaultCode` (`BANKING_<DOM>_<SEQ>`) they map to.
- Whether the operation is mutating (requires `X-Idempotency-Key` and idempotency handling).
- Whether it emits events (requires `outbox_events` in the same transaction).
- Concurrency implications (optimistic `@Version` or ordered pessimistic locking for transfers).
- Hidden flows or dependencies (e.g. scheduler interaction, cache invalidation, audit logging).

---

## Phase 2 — Implementation

### 2.1 Write the minimal implementation

- Write the simplest code that makes the failing test pass. No speculative generality, no flexibility "for later".
- Follow the layering: **API (controllers) → Service (orchestration/transaction) → Domain (entities/value objects) → Infrastructure (repositories, gateways, config)**.
- Every mutating endpoint requires idempotency via `IdempotentOperationExecutor`.
- Events are written to `outbox_events` in the same DB transaction as the business operation (Transactional Outbox).
- Transfers use ordered pessimistic locking (`PESSIMISTIC_WRITE` on ascending UUIDs). Deposits and withdrawals use optimistic locking (`@Version`).

### 2.2 Document every class and method via JavaDoc

**All code must be documented via JavaDocs.** This is non-negotiable:

- **Every class** must have a class-level JavaDoc explaining its responsibility, its role in the layer, and its invariants.
- **Every method** must have a JavaDoc explaining:
  - What it does and what it returns.
  - Parameters and their constraints.
  - Thrown exceptions and the `FaultCode` they carry.
  - Transactional behavior (whether it runs inside `@Transactional`, `TransactionTemplate`, or `REQUIRES_NEW`).
  - Concurrency and thread-safety guarantees.
- **Every decision or behavior that is not obvious in the code** must be documented:
  - Hidden flows (e.g. scheduler-triggered retries, cache eviction on 401, outbox dispatch).
  - Hidden dependencies (e.g. Redis availability for JWT blacklist fail-closed, external PSP reachability).
  - Non-obvious ordering (e.g. lock acquisition order in `TransferService`).
  - Links to the relevant ADR or `README.md` section where the decision is recorded.

Use standard Javadoc tags (`@param`, `@return`, `@throws`, `@see`) and link to related ADRs (`@see ADR-0003`) where applicable.

### 2.3 Run the tests

- Run the new test and the full related suite; everything must be green.
- Run the build: `./mvnw -q compile` and `./mvnw test -Dspring.profiles.active=integration-test`.

---

## Phase 3 — Commit

Commit discipline keeps the history usable for `git bisect` and for understanding why decisions were made.

### 3.1 Maximum one commit per file

A single logical change must not span multiple files in separate commits when it can be one commit. Conversely, do not bundle unrelated files into one commit just to reduce commit count. Prefer granularity:

- One feature or fix → one commit (even if it touches several files that belong to the same change).
- Refactoring vs behavior change → separate commits.

### 3.2 Prefer committing hunks; keep the git tree detailed

- Use `git add -p` (hunk staging) to commit only the relevant portions of a file when a file contains both related and unrelated changes.
- Keep the git tree as detailed as possible: small, reviewable hunks rather than monolithic diffs.
- Avoid `git add -A` when it would bundle unrelated work.

### 3.3 Conventional commit with full description

Every commit message must follow **Conventional Commits**:

```text
<type>(<scope>)<!>: <subject>

<body>

<footer(s)>
```

- **Subject:** imperative mood ("add", not "added"), lowercase after the colon, no trailing period, 72 characters or fewer.
- **Body:** wrap at 72 columns. Detail **what** was done and, crucially, **why** it was done. Explain the approach, trade-offs, and how it was verified (which tests pass, which scenarios were covered).
- **Footers:** `ADR: <id>` when the change implements or is constrained by a decision; `Refs: #123` / `Closes: #123` for issues; `BREAKING CHANGE: <description>` for incompatible changes to persisted formats, wire protocol, public API, or fault codes.

Types: `feat`, `fix`, `test`, `refactor`, `perf`, `docs`, `build`, `ci`, `chore`, `style`, `revert`.

Scopes: `account`, `transaction`, `pix`, `boleto`, `auth`, `compliance`, `shared`, `security`, `observability`, `config`, `deps`, `ci`, `docs`, `adr`.

Examples:

```text
feat(pix): add automatic PIX charge expiration

PIX charges with status PENDING expired for more than 3600s are marked
as EXPIRED by the PixExpirationScheduler, freeing the PIX key for reuse.

The scheduler queries charges whose expires_at is in the past and whose
status is PENDING, using the partial index idx_pix_charges_expiration.
Each expiration runs in its own transaction with REQUIRES_NEW so a
failure on one charge does not block the others.

ADR: ADR-0017
```

```text
fix(transfer): acquire locks in ascending UUID order

Two concurrent transfers between the same account pair in opposite
directions could deadlock because locks were acquired in request order.
Both accounts are now locked with PESSIMISTIC_WRITE in ascending UUID
order before any validation or mutation, eliminating circular wait.

ADR: ADR-0003
```

### 3.4 Commit hygiene

- `WIP`, `fixup!`, and `squash!` commits are fine locally; clean them with interactive rebase before pushing.
- Force-push only on your own feature branch (`--force-with-lease`). Never force-push `main`.
- Never commit secrets, credentials, large binaries, or generated artifacts (`target/`, heap dumps).
- Do not commit reformatting of files you did not otherwise change.

---

## Phase 4 — Pull request

### 4.1 Open a PR

- Branch from `main` using `<type>/<kebab-description>` (e.g. `feat/pix-charge-expiration`, `fix/boleto-webhook-ip`).
- Open as **Draft** until CI is green; mark **Ready for review** only then.
- Fill out the template in `.github/PULL_REQUEST_TEMPLATE.md` completely.
- Title follows the same Conventional Commits format as commits.

### 4.2 PR content requirements

| Section | Requirement |
|---|---|
| Summary | What changes and why now (one or two sentences). |
| Context | Related ADR(s), README section, issue. |
| Approach | Design in brief and main alternative rejected. |
| Invariants touched | Which correctness properties could be affected and how you know they still hold. |
| Tests | What was added/changed and at which layer; for bug fixes, the test that now passes. |
| Evidence | Real numbers only (test runs, benchmarks with methodology). Never estimate. |
| Risk and rollback | Blast radius, how to revert, any persisted-format/protocol change flagged. |
| Docs | ADR written/updated, README/guides updated, JavaDoc coverage verified. |

### 4.3 Checklist before review

- [ ] Title and commits follow Conventional Commits; commits are small and conventional.
- [ ] CI is green: build, tests, dev-profile-guard, vulnerability scan.
- [ ] New behavior covered by tests written first (TDD) at the right layer.
- [ ] Every class and method has JavaDoc; non-obvious behavior/decisions documented.
- [ ] Bug fix includes a regression test.
- [ ] Every test is intentional and verifies breakable or little-known behavior.
- [ ] Tests simulate production as much as possible (Testcontainers, real DBs, WireMock for PSP).
- [ ] Persisted format/protocol changes are Flyway-versioned and marked `BREAKING CHANGE`.
- [ ] ADR included or linked if a design decision was made or changed.
- [ ] README, guides, glossary updated where the change makes them stale.
- [ ] No CI gate, rule, or security invariant weakened.
- [ ] No secrets, large binaries, or generated artifacts.

### 4.4 Review and merge

- Reviewers check that the change does what the title says and nothing else; tests are meaningful; risks are honest.
- Respond to every comment: fix it or explain why not.
- Default merge strategy: **rebase and merge** (linear history). Delete the branch after merging.

---

## Quick reference

| Step | Command / action |
|---|---|
| Write failing test | `./mvnw test -Dtest=MyTest -Dspring.profiles.active=integration-test` |
| Implement | Edit source; add JavaDoc to every class/method |
| Run suite | `./mvnw test -Dspring.profiles.active=integration-test` |
| Stage hunks | `git add -p <file>` |
| Commit | `git commit` with Conventional Commits + body + footers |
| Open PR | Fill `.github/PULL_REQUEST_TEMPLATE.md`; open as Draft; request review when CI green |
