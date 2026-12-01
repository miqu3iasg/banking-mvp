# ADR-0002 Database-based idempotency

## Context

Clients resend requests after network timeouts. Without idempotency, a retry of a mutating operation (deposit, withdrawal, transfer, PIX charge) could credit or debit a value twice. Every mutating endpoint needed a safe retry mechanism.

## Decision

Every mutating operation requires the `X-Idempotency-Key` header. The key, operation type, and serialized response are stored in the `idempotency_keys` table with a 24h TTL using `INSERT ... ON CONFLICT DO NOTHING`. Concurrent requests with the same key follow the claim-winner / await pattern: the loser polls until the winner completes.

Implementation evidence (observed in code):
- `src/main/java/com/miqu3iasg/banking/shared/idempotency/IdempotentOperationExecutor.java`
- `src/main/java/com/miqu3iasg/banking/shared/idempotency/IdempotencyService.java`
- `src/main/java/com/miqu3iasg/banking/shared/idempotency/IdempotencyKey.java`
- `src/main/java/com/miqu3iasg/banking/shared/idempotency/IdempotencyKeyRepository.java`
- Database table `idempotency_keys` (idempotency_key PK, response_body, status, operation_type, created_at, expires_at)

## Alternatives Considered

### No idempotency (retry = new operation)

Each retry is treated as a brand-new operation. Rejected because retries after timeouts would duplicate financial effects (double credit/debit).

### Distributed idempotency store (Redis)

Store idempotency keys in Redis. Rejected because the database is already the source of truth for financial state; keeping idempotency in the same DB guarantees atomicity with the business effect.

## Consequences

### Positive

- Exactly-once effect within the 24h TTL window
- Covers crash-after-commit and crash-before-reply scenarios
- Replays return the original stored response

### Negative

- Additional write per mutating request
- Concurrent losers wait for the winner, with possible `IdempotencyTimeoutException`
- Retries after the 24h window are treated as new operations

## References

- `docs/overview/technical-description.md` (section 6, Data structures)
- `README.md` (Design decisions, Database-based idempotency)
- `src/main/java/com/miqu3iasg/banking/shared/idempotency/`
