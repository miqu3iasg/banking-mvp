<!--
Title format (Conventional Commits): <type>(<scope>): <subject>
Example: feat(pix): add automatic PIX charge expiration
Open as Draft until CI is green. See docs/guides/pull-request-guidelines.md
-->

## Summary

<!-- What changes and why now, in one or two sentences. -->

## Context

- ADR(s): <!-- e.g. ADR-0001, or N/A -->
- Related section(s): <!-- e.g. README "Transfers", docs/overview/technical-description.md section 7, or N/A -->
- Issue: <!-- Closes #123, or N/A -->

## Approach

<!-- The design in brief and the main alternative you rejected. Skip for trivial changes. -->

## Invariants touched

<!--
Which correctness properties could this affect (idempotency, outbox, transfer lock ordering,
optimistic locking, transaction atomicity, JWT blacklist fail-closed...)
and how do you know they still hold? Write "None" with a reason if truly untouched.
-->

## Tests

<!--
What was added or changed, and at which layer (unit, integration, concurrency, E2E).
Bug fix: the failing test or scenario that now passes.
List exactly what you ran.
-->

## Evidence

<!-- Measured results only: test runs, benchmark with methodology. "N/A" if none. Never estimate. -->

## Risk and rollback

<!-- What could go wrong, blast radius, how to revert. Flag any persisted format or protocol change. -->

## Docs

<!-- ADR written or updated, README/guides/glossary updated, docs/bugs entry if a bug was found. "N/A" with reason. -->

## Checklist

- [ ] Title and commits follow Conventional Commits; commits are small
- [ ] CI is green: build, tests, dev-profile-guard, vulnerability scan
- [ ] New behavior is covered by tests written first (TDD) at the right layer
- [ ] Bug fix includes a regression test
- [ ] Persisted format / protocol changes are versioned (Flyway) and marked `BREAKING CHANGE`
- [ ] An ADR is included or linked if a design decision was made or changed
- [ ] README, guides, and glossary updated where this change makes them stale
- [ ] No CI gate, rule, or security invariant was weakened
- [ ] No fabricated numbers in docs
- [ ] No secrets, large binaries, or generated artifacts
