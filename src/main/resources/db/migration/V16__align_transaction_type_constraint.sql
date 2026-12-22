-- Align chk_transaction_type with the TransactionType enum values written by the
-- application. PIX_DEBIT/PIX_CREDIT/BOLETO_PAYMENT were removed from the enum.
ALTER TABLE transactions DROP CONSTRAINT IF EXISTS chk_transaction_type;

ALTER TABLE transactions
    ADD CONSTRAINT chk_transaction_type CHECK (type IN (
        'DEBIT',
        'CREDIT',
        'TRANSFER_DEBIT',
        'TRANSFER_CREDIT'
    ));
