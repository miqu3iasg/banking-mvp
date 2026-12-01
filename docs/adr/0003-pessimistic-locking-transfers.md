# ADR-0003 Pessimistic locking for transfers, optimistic for other operations

## Context

Concurrent transfers between the same account pair, in opposite directions, can cause deadlocks if locks are acquired in different orders. Deposits and withdrawals on a single account have lower contention and can use cheaper optimistic locking.

## Decision

`TransferService` acquires `PESSIMISTIC_WRITE` (`SELECT FOR UPDATE`) on both accounts, ordered by ascending UUID, before any validation or mutation. Deposits and withdrawals use optimistic locking via `@Version`, with up to 3 attempts on conflict (dedicated `RetryTemplate`).

Implementation evidence (observed in code):
- `src/main/java/com/miqu3iasg/banking/transaction/service/TransferService.java`
- `src/main/java/com/miqu3iasg/banking/account/service/AccountService.java` (optimistic locking via `@Version`, retry template)
- Entities use `@Version` for optimistic locking

## Alternatives Considered

### Pessimistic locking in arbitrary order

Acquire locks on both accounts in the order they appear in the request. Rejected because concurrent transfers in opposite directions (A→B and B→A) can deadlock.

### Optimistic locking for transfers

Use `@Version` retry for transfers as well. Rejected because transfers touch two accounts; under high contention the retry loop could thrash, and pessimistic ordering provides a stronger deadlock guarantee.

## Consequences

### Positive

- Deadlock elimination by deterministic lock ordering
- Guarantee that balance does not change between read and write

### Negative

- Longer lock retention on transfers (both accounts locked for the whole transaction)
- Possible serialization on accounts with high concurrent transfer volume

## References

- `docs/overview/technical-description.md` (section 7, Transfer flow)
- `README.md` (Design decisions, Pessimistic locking for transfers)
