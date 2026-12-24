-- Scope the transaction ledger idempotency uniqueness by account so two users
-- may reuse the same client key on different accounts.
DROP INDEX IF EXISTS idx_transactions_idempotency;

CREATE UNIQUE INDEX idx_transactions_idempotency
    ON transactions (account_id, idempotency_key, type);
