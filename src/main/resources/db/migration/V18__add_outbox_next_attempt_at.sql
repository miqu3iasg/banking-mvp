-- Persist the exponential retry instant so the outbox processor honours backoff between
-- failed attempts instead of retrying on every poll.
ALTER TABLE outbox_events
    ADD COLUMN next_attempt_at TIMESTAMPTZ;

CREATE INDEX idx_outbox_next_attempt
    ON outbox_events (next_attempt_at)
    WHERE status = 'PENDING';
