package com.miqu3iasg.banking.compliance.document;

/**
 * Validates Brazilian customer documents (CPF and CNPJ).
 *
 * <p>The only implementation is {@link BrazilianDocumentValidator}, which checks the Receita
 * Federal check digits. Implementations accept formatted input, so callers may pass masks.
 */
public interface DocumentValidator {

    /**
     * Validates the given document number.
     *
     * <p>Routes on the number of digits: eleven digits are validated as a CPF and fourteen as a
     * CNPJ. Any other length is rejected. The method returns normally when the document is valid
     * and throws otherwise; it never returns a boolean.
     *
     * @param documentNumber the document number to validate, may be formatted, never {@code null}
     * @throws com.miqu3iasg.banking.compliance.exception.InvalidCpfException if the value is blank,
     *     has an unsupported length, or fails CPF validation
     * @throws com.miqu3iasg.banking.compliance.exception.InvalidCnpjException if it has fourteen
     *     digits and fails CNPJ validation
     */
    void validate(String documentNumber);
}
