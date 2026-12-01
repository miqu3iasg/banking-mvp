# ADR-0009 PIX webhook batch partial-failure tolerance

## Context

`PixWebhookController` returned HTTP 500 on the first failed payment in a batch, preventing remaining payments in the same batch from being processed. This could cause PIX payments to be left uncredited if Efí Bank does not retry the batch.

## Decision

`PixWebhookController` iterates all payments in the batch independently, catching per-payment exceptions and continuing. It returns 200 if at least one payment was processed; failed payments are published to the Transactional Outbox for retry. Returns 500 only if the entire batch fails to parse.

Implementation evidence (observed in code):
- `src/main/java/com/miqu3iasg/banking/pix/api/PixWebhookController.java`
- `src/main/java/com/miqu3iasg/banking/pix/service/PixService.java`

## Alternatives Considered

### Fail entire batch on first error (previous behavior)

Return 500 on first failed payment. Rejected because it blocks remaining payments and can leave PIX payments uncredited.

### Per-payment retries inline in the controller

Retry each failed payment synchronously until success. Rejected because it blocks the webhook response and can cause timeouts; the outbox provides asynchronous retry instead.

## Consequences

### Positive

- Each payment is processed or retried; no lost credits
- Batch isolation: one failing payment does not block others

### Negative

- Returns 200 even when some payments failed (retry via outbox handles them)
- Slightly more complex controller logic

## References

- `README.md` (Design decisions, PIX webhook batch partial-failure tolerance)
- ADR-0001 (Transactional Outbox)
