-- V14 assigned every pre-existing global idempotency key to the system scope,
-- but only webhook keys were created by system callers. Move legacy user keys
-- into the dedicated 'legacy' scope so they cannot be mistaken for webhook
-- rows. The application rejects reuse of an active legacy key until it expires
-- instead of executing the same logical operation twice.
UPDATE idempotency_keys
SET owner_id = 'legacy'
WHERE owner_id = 'system'
  AND operation_type NOT IN ('PIX_WEBHOOK_PAYMENT', 'BOLETO_WEBHOOK');
