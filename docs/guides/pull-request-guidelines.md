# Pull request guidelines — banking-mvp

A pull request (PR) is the unit of review and integration. For a banking platform where subtle bugs live in rare interleavings, review is a correctness tool, not a formality.

This guide is written in **English** and should be read together with [`CONTRIBUTING.md`](../../CONTRIBUTING.md) and the template in [`.github/PULL_REQUEST_TEMPLATE.md`](../../.github/PULL_REQUEST_TEMPLATE.md).

---

## 1. The PR template

The PR template lives in **`.github/PULL_REQUEST_TEMPLATE.md`**. GitHub pre-fills it for every new PR. Fill in every section; write "N/A" with a reason instead of deleting a section. This guide explains _how to think about_ each section; the template is the checklist.

---

## 2. Principles

1. **One concern per PR.** A PR does one thing: one feature slice, one bug fix, one refactoring, one ADR. Do not mix a refactoring with a behavior change.
2. **Small.** Target **400 changed lines or fewer** (excluding generated code and fixtures). Larger PRs are split, stacked, or justified in the description. Review quality drops sharply with size.
3. **Within a single concern.** A PR never mixes unrelated work without justification.
4. **Self-explanatory.** The reviewer should understand _what_, _why_, and _how it was verified_ without reading the code first.
5. **Green before review.** Open as **Draft** while work is in progress; mark **Ready for review** only when CI is green.

---

## 3. Title

The title follows the Conventional Commits format (see [`commit-guidelines.md`](./commit-guidelines.md)):

```text
feat(pix): add automatic PIX charge expiration
fix(auth): reject blacklisted JWT when Redis is unavailable
docs(adr): record transactional outbox decision
```

If the PR is squash-merged, the title becomes the commit message, so it must be correct.

---

## 4. Description: what the template asks and why

| Section                | What to write                                                                                                                                                             |
| ---------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Summary**            | One or two sentences: what changes and why now.                                                                                                                           |
| **Context / links**    | Related ADR(s), `README.md` section, issue. Example: `ADR-003`, "Transfers" section of the README.                                                                        |
| **Approach**           | The design in brief, and the main alternative rejected. Skip for trivial changes.                                                                                         |
| **Invariants touched** | Which correctness properties this could affect (idempotency, outbox, transfer lock ordering, optimistic locking, transaction atomicity) and how you know they still hold. |
| **Tests**              | What was added or changed and at which layer (unit, integration, concurrency, E2E). For a bug fix: the test or scenario that now passes.                                  |
| **Evidence**           | Real numbers only: seeds executed, simulated hours, mutation score, benchmark with methodology. Never estimate.                                                           |
| **Risk and rollback**  | What could go wrong, blast radius, how to revert. Flag any persisted format or protocol change.                                                                           |
| **Docs**               | ADR written/updated, README updated, guides updated, `docs/bugs/` entry if a bug was found.                                                                               |

---

## 5. Checklist (mirrors the template)

Before requesting review, confirm:

- [ ] Title follows Conventional Commits; commits are small and conventional.
- [ ] CI is green: build, tests, dev-profile-guard, vulnerability scan.
- [ ] New behavior is covered by tests written first (TDD) at the right layer.
- [ ] Bug fix includes a regression test.
- [ ] Every class and method has JavaDoc; non-obvious behavior/decisions documented (hidden flows, hidden dependencies).
- [ ] Every test is intentional and verifies breakable or little-known behavior; tests simulate production as much as possible.
- [ ] No determinism leak / no forbidden API calls in layers where they do not apply (if applicable).
- [ ] If a persisted format, wire message, or replicated command changed: Flyway schema versioning included and the change marked as `BREAKING CHANGE`.
- [ ] If a design decision was made or changed: an ADR is included or linked.
- [ ] README, guides, and `AGENTS.md` updated where the change makes them outdated.
- [ ] No CI gate, rule, or security invariant was weakened. If one was, the PR explains why and an ADR exists.
- [ ] No fabricated numbers in docs.
- [ ] No secrets, large binaries, or generated artifacts.

---

## 6. Size, splitting, and stacking

- Prefer **vertical slices that are individually mergeable** over horizontal layers that only work together.
- If a change needs a preparatory refactoring, send the refactoring first as its own PR.
- For dependent work, you may **stack** PRs (each targeting the previous branch). State the order in each description and merge bottom-up.
- Pure moves/renames: one PR with no logic changes, so the diff is trivially reviewable.

---

## 7. Review: what reviewers look for

General:

- Does the change do what the title says, and nothing else?
- Are the tests meaningful (would they fail if the code were wrong)? No `sleep`, retries, or weakened assertions to pass?
- Is the description honest about risks and limitations?

By area:

| Area           | Focus                                                                                                             |
| -------------- | ----------------------------------------------------------------------------------------------------------------- |
| `account`      | Creation, blocking, unblocking, closing; document validation; idempotency on account opening                      |
| `transaction`  | Deposit, withdrawal, transfer; ordered pessimistic locking; optimistic locking (`@Version`); history              |
| `pix`          | Charges, PIX keys, webhook (IP allowlist, trusted-proxy), mTLS to Efí Bank, expiration                            |
| `boleto`       | Issuance, payment webhook, expiration scheduling, standardized fault codes                                        |
| `auth`         | RS256 JWT + rotation, JWKS, TOTP MFA, API Keys, RBAC, lockout, rate limiting, fail-closed blacklist, audit log    |
| `compliance`   | CPF/CNPJ validation via BrasilAPI                                                                                 |
| `shared`       | Idempotency (`IdempotentOperationExecutor`), outbox (`OutboxProcessor`), global exceptions, observability, config |
| `docs` / `adr` | Real alternatives; honest negatives; template followed; links resolve                                             |

---

## 8. Author and reviewer etiquette

- Respond to every comment: fix it, or explain why not. Do not resolve a thread you did not address.
- Push fixes as new small commits during review (`fixup!` is fine), then clean up with rebase before merge, if the team prefers a tidy history.
- Review feedback is about the code and the design, not the person. Distinguish **blocking** from **nit**.
- A reviewer who cannot validate a claim asks for the evidence rather than assuming it.

---

## 9. Merge

Requirements: CI green, all review threads resolved, branch up to date with `main`.

- Default strategy: **rebase and merge** to keep each small conventional commit. Squash only when the branch history is not worth preserving.
- Delete the branch after merging.
- A PR that finds a bug adds a regression test entry (and, if applicable, updates the relevant ADR/runbook).

---

## 10. Individual workflow

Even when you are the only contributor, keep the same process: open a PR, let CI run, read the full diff as a reviewer, and complete the checklist. The value is the pause and the paper trail.
