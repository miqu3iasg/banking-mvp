# Commit guidelines — banking-mvp

**banking-mvp** uses **Conventional Commits 1.0.0**, with small, frequent commits, each carrying a meaningful description. The history is a project artifact: it is how we bisect a failing issue, explain a design change months later, and show the evolution of the system.

All documents in this repository, including this guide, are written in **English**.

---

## 1. Principles

1. **Small.** One logical change per commit. If you need "and" to describe it, split it.
2. **Maximum one commit per file.** A single logical change should result in at most one commit touching a given file. Do not split one file's change across multiple commits unless the file contains genuinely unrelated work.
3. **Prefer committing hunks.** Use `git add -p` (hunk staging) to commit only the relevant portions of a file. Keep the git tree as detailed as possible — small, reviewable hunks rather than monolithic diffs. Avoid `git add -A` when it would bundle unrelated work.
4. **Frequent.** Commit every time you reach a coherent, green step (a TDD red-green-refactor cycle usually ends in one or two commits). Do not accumulate a day of work.
5. **Described.** The subject says _what_; the body says _why_. A commit with a non-trivial change and no body is incomplete. The body must detail what was done and why it was done.
6. **Always green.** Every commit on a shared branch must build and pass the fast test suite. This keeps `git bisect` usable, which matters a lot when hunting a business bug.
7. **Behavior and structure never mix.** A refactoring (no behavior change) and a feature or fix go in separate commits.

---

## 2. Format

```text
<type>(<scope>)<!>: <subject>

<body>

<footer(s)>
```

- Blank line between subject, body, and footers.
- **Subject:** imperative mood ("add", not "added" or "adds"), lowercase after the colon, no trailing period, **72 characters or fewer**.
- **Body:** wrap at 72 columns. Detail **what** was done and **why** it was done. Explain motivation, approach, trade-offs, and how it was verified (which tests pass, which scenarios were covered). Reference the ADR or relevant section when applicable.
- **Footers:** `Refs:`, `Closes:`, `BREAKING CHANGE:`, `ADR:` (see section 5).

---

## 3. Types

| Type       | Use for                                                        |
| ---------- | -------------------------------------------------------------- |
| `feat`     | New capability or behavior                                     |
| `fix`      | Bug fix                                                        |
| `test`     | Adding or improving tests only (new test, concurrency scenario)|
| `refactor` | Restructuring with no behavior change                          |
| `perf`     | Performance improvement (include before/after numbers in body, from a real run) |
| `docs`     | Documentation, ADRs, guides, comment-only changes              |
| `build`    | Maven, dependencies, toolchain                                 |
| `ci`       | GitHub Actions, hooks, quality gates                           |
| `chore`    | Maintenance that fits nowhere else                             |
| `style`    | Formatting only                                                |
| `revert`   | Reverts a previous commit (body must say which commit and why) |

---

## 4. Scopes

The scope is the **module or area** touched. Use one scope; if a change genuinely spans several modules, omit the scope or split the commit.

`account`, `transaction`, `pix`, `boleto`, `auth`, `compliance`, `shared`, `security`, `observability`, `config`, `deps`, `ci`, `docs`, `adr`.

---

## 5. Footers and project conventions

- **`ADR: ADR-003`**: when the change implements or is constrained by an architecture decision.
- **`Refs: #123`** / **`Closes: #123`**: issue links.
- **`BREAKING CHANGE: <description>`**: for incompatible changes to persisted formats, wire protocol, public client API, or fault codes. Add `!` after the scope too (`feat(pix)!: ...`). Changes to persisted formats (tables, columns, `idempotency_keys`, `outbox_events`) or replicated command semantics are **always** breaking and need schema versioning (Flyway).

---

## 6. Examples

Good:

```text
feat(pix): add automatic PIX charge expiration

PIX charges with status PENDING expired for more than 3600s are
marked as EXPIRED by the PixExpirationScheduler,
freeing the PIX key for reuse.

ADR: ADR-017
```

```text
fix(auth): reject blacklisted JWT when Redis is unavailable

TokenBlacklistService.isBlacklisted() returns true (rejects) when
Redis is unavailable, configured by auth.redis.fail-open=false,
so revoked tokens never remain valid during a Redis outage.
```

```text
refactor(shared): extract FaultCode to shared base class
```

```text
test(account): add 12-thread deposit concurrency scenario
```

```text
docs(adr): record transactional outbox decision
```

Bad:

```text
fix stuff
update pix
WIP
feat(pix): added expiration, fixed boleto bug, and bumped gRPC   <- three changes, wrong tense
Fix: Login.                                                    <- vague, capitalized, period
```

---

## 7. Small and frequent commits: practical rules

- Aim for commits under roughly **200 changed lines** (excluding generated code and test fixtures). Larger is allowed only when it cannot be split without breaking the build; explain why in the body.
- With TDD, the typical rhythm is: failing test, minimal implementation, refactor. Commit the test and the implementation **together** (so every commit is green), and commit the refactor separately.
- **Do not commit a failing test on its own** on a shared branch. The only exception is local work you will clean up before pushing.
- A bug fix includes its regression test in the **same** commit.
- Mechanical changes (renames, formatting, moves) get their own commit, with no logic mixed in.
- Spec/ADR changes are separate `docs` commits from the code that implements them, unless the code change would be meaningless without it.

---

## 8. Local history hygiene

- `WIP`, `fixup!` and `squash!` commits are fine **locally**. Clean them up with interactive rebase (`git rebase -i`) before pushing or opening a PR.
- You may force-push **your own feature branch** (prefer `--force-with-lease`). Never force-push `main`.
- Never commit secrets, credentials, large binaries, or generated artifacts (`target/`, heap dumps, generated test reports).
- Do not commit reformatting of files you did not otherwise change.

---

## 9. Branches and merge

- Branch names: `<type>/<kebab-description>`, e.g. `feat/pix-expiration`, `fix/boleto-webhook-ip`, `docs/adr-outbox`.
- `main` is always green and always in "all gates pass" state.
- The default merge strategy is **rebase and merge** (linear history), so every commit on a branch must itself be a good Conventional Commit. Use squash only for a PR whose commits are not worth keeping, and then the squash message must follow this guide.
- The PR title follows the same format (see `docs/guides/pull-request-guidelines.md`).

---

## 10. For AI agents

Agents follow exactly the same rules: small commits, correct type and scope, a body explaining _why_, and the `ADR:` footer when applicable. Agents commit only when the user asks them to, and never rewrite published history.
