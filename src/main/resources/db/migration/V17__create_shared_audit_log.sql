-- Shared audit trail for account and transaction lifecycle events. Separate from the
-- auth audit_log table created in V8.
CREATE TABLE shared_audit_log (
    id          UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    entity_type VARCHAR(50)  NOT NULL,
    entity_id   UUID         NOT NULL,
    action      VARCHAR(20)  NOT NULL,
    actor_id    UUID,
    description VARCHAR(500),
    before_data JSONB,
    after_data  JSONB,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_shared_audit_entity ON shared_audit_log (entity_type, entity_id);
CREATE INDEX idx_shared_audit_actor ON shared_audit_log (actor_id);
CREATE INDEX idx_shared_audit_created_at ON shared_audit_log (created_at);
