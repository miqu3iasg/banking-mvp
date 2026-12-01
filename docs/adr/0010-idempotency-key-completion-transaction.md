# ADR-0010 Idempotency key completion in same transaction

## Context

`IdempotencyService.completeKey()` and `markProcessed()` used `Propagation.REQUIRES_NEW`, committing the idempotency key independently of the business transaction. If the business transaction rolled back after the key was marked `COMPLETED`, the client received an error but the key was already consumed — a safe retry became impossible.

## Decision

Remove `Propagation.REQUIRES_NEW` from `completeKey` and `markProcessed`. Complete the key within the caller's transaction using `TransactionSynchronization.afterCommit`, so the key is only marked `COMPLETED` after the business transaction commits successfully.

Implementation evidence (observed in code):
- `src/main/java/com/miqu3iasg/banking/shared/idempotency/IdempotencyService.java`

## Alternatives Considered

### Keep `REQUIRES_NEW` (previous behavior)

Commit the idempotency key in its own transaction. Rejected because it breaks atomicity between the business effect and the idempotency record.

### Complete key before business transaction

Mark the key complete before running the business logic. Rejected because if the business logic fails, the key is consumed and the operation cannot be safely retried.

## Consequences

### Positive

- Atomicity between business effect and idempotency record
- Safe retries: if the business transaction rolls back, key completion is also rolled back

### Negative

- Idempotency key lock is held for the duration of the business transaction
- Slightly longer lock contention on high-contention keys

## References

- `README.md` (Design decisions, Idempotency key completion in same transaction)
- ADR-0002 (Database-based idempotency)
- `src/main/java/com/miqu3iasg/banking/shared/idempotency/IdempotencyService.java`
