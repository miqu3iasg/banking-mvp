package com.miqu3iasg.banking.compliance.document;

/** Validates Brazilian customer documents (CPF/CNPJ). */
public interface DocumentValidator {

    /**
     * Validates the given document number.
     *
     * @param documentNumber the document number to validate, never {@code null}
     */
    void validate(String documentNumber);
}
