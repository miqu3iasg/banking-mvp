# ADR-0001 Transactional Outbox instead of direct event publishing

## Context

Financial operations cannot lose events. Publishing to a message broker after the database commit creates a failure window: the database confirms the transaction, the event publishing fails, and the event is lost. The system needed a reliable event delivery mechanism without introducing a distributed message broker (Kafka/RabbitMQ) and its operational complexity.

## Decision

Events are written to the `outbox_events` table in the same database transaction as the business operation. The `OutboxProcessor` periodically queries pending events, dispatches each one, and marks it as processed.

Implementation evidence (observed in code):
- `src/main/java/com/miqu3iasg/banking/shared/outbox/OutboxProcessor.java`
- `src/main/java/com/miqu3iasg/banking/shared/outbox/OutboxEvent.java`
- `src/main/java/com/miqu3iasg/banking/shared/outbox/OutboxRepository.java`
- `src/main/java/com/miqu3iasg/banking/shared/outbox/OutboxEventDispatcher.java`
- Database table `outbox_events` (id, event_type, aggregate_id, payload JSONB, status, attempts, timestamps)

## Alternatives Considered

### Direct event publishing after commit

Publish events to a broker immediately after the DB transaction commits. Rejected because a failure between commit and publish loses the event, and there is no retry mechanism.

### Message broker (Kafka / RabbitMQ)

Introduce a distributed message broker for event delivery. Rejected because it adds operational complexity and infrastructure overhead; the transactional outbox provides at-least-once delivery without a broker.

## Consequences

### Positive

- At-least-once delivery, resilient to JVM failures
- No distributed transactions or two-phase commit
- Consistent audit trail by construction (events stored in the same DB as business data)

### Negative

- Additional latency of up to `interval-ms` (default 5s) before an event is dispatched
- Possible duplication: consumers must be idempotent
- Requires a cleanup routine for old processed records
- Throughput limited to the outbox processor polling rate

## References

- `docs/overview/technical-description.md` (section 7, Data and control flows)
- `README.md` (Design decisions, Transactional Outbox)
- `src/main/java/com/miqu3iasg/banking/shared/outbox/`
