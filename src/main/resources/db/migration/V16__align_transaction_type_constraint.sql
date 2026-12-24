-- Align chk_transaction_type with the TransactionType enum values written by the
-- application. PIX_DEBIT/PIX_CREDIT/BOLETO_PAYMENT were removed from the enum.
ALTER TABLE transactions DROP CONSTRAINT IF EXISTS chk_transaction_type;

-- Reclassify legacy transaction types to current enum values before
-- applying the check constraint, so existing rows do not violate it.
UPDATE transactions SET type = 'DEBIT' WHERE type = 'PIX';
UPDATE transactions SET type = 'DEBIT' WHERE type = 'PIX_DEBIT';
UPDATE transactions SET type = 'CREDIT' WHERE type = 'PIX_CREDIT';
UPDATE transactions SET type = 'DEBIT' WHERE type = 'BOLETO_PAYMENT';

ALTER TABLE transactions
    ADD CONSTRAINT chk_transaction_type CHECK (type IN (
        'DEBIT',
        'CREDIT',
        'TRANSFER_DEBIT',
        'TRANSFER_CREDIT'
    ));
