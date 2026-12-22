-- Scope idempotency keys per owner so a key supplied by one user cannot replay
-- another user's response. Existing rows belong to the shared system scope.
ALTER TABLE idempotency_keys
    ADD COLUMN IF NOT EXISTS owner_id VARCHAR(100) NOT NULL DEFAULT 'system';

ALTER TABLE idempotency_keys
    ALTER COLUMN owner_id DROP DEFAULT;

ALTER TABLE idempotency_keys
    DROP CONSTRAINT IF EXISTS idempotency_keys_pkey;

ALTER TABLE idempotency_keys
    ADD PRIMARY KEY (owner_id, idempotency_key);
