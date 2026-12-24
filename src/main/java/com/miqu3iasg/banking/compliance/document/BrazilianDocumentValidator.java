package com.miqu3iasg.banking.compliance.document;

import com.miqu3iasg.banking.compliance.exception.InvalidCnpjException;
import com.miqu3iasg.banking.compliance.exception.InvalidCpfException;
import org.springframework.stereotype.Component;

/**
 * Validates Brazilian CPF and CNPJ document numbers using check digit verification per Receita
 * Federal rules.
 *
 * <p>Non-digit characters are stripped first, so masked input is accepted. The digit count selects
 * the algorithm: 11 digits means CPF, 14 means CNPJ. Because the routing happens before any type
 * information is known, every other length — including a 14-digit value that is not a valid CNPJ
 * shape — is reported as {@link InvalidCpfException}, not {@link InvalidCnpjException}.
 *
 * <p>Sequences with a single repeated digit (for example {@code 00000000000}) are rejected
 * explicitly: they satisfy the check-digit arithmetic and would otherwise pass.
 */
@Component
public class BrazilianDocumentValidator implements DocumentValidator {

    /**
     * Validates a CPF or CNPJ from its digits.
     *
     * <p>A {@code null} or blank value is rejected before any parsing. Digits are extracted with
     * {@code replaceAll("\\D", "")}, so masks are accepted and letters are ignored.
     *
     * @param documentNumber the document to validate
     * @throws InvalidCpfException if the value is blank, has a length other than 11 or 14, or fails
     *     CPF validation
     * @throws InvalidCnpjException if it has 14 digits and fails CNPJ validation
     */
    @Override
    public void validate(String documentNumber) {
        if (documentNumber == null || documentNumber.isBlank()) {
            throw new InvalidCpfException(documentNumber, "document number must not be blank");
        }

        String digits = documentNumber.replaceAll("\\D", "");

        if (digits.length() == 11) {
            validateCpf(documentNumber, digits);
        } else if (digits.length() == 14) {
            validateCnpj(documentNumber, digits);
        } else {
            throw new InvalidCpfException(
                    documentNumber, "document must be a valid CPF (11 digits) or CNPJ (14 digits)");
        }
    }

    /**
     * Validates the two CPF check digits.
     *
     * <p>The first digit is computed over the first nine digits, the second over the first ten
     * (including the first check digit).
     *
     * @param original the value as supplied, echoed back in the exception
     * @param digits the extracted digits, exactly 11 characters
     * @throws InvalidCpfException if all digits are equal or either check digit is wrong
     */
    private void validateCpf(String original, String digits) {
        if (hasAllSameDigits(digits)) {
            throw new InvalidCpfException(original, "all digits are identical");
        }

        int first = computeCpfDigit(digits, 9);

        int second = computeCpfDigit(digits, 10);

        if (digits.charAt(9) - '0' != first || digits.charAt(10) - '0' != second) {
            throw new InvalidCpfException(original, "check digits do not match");
        }
    }

    /**
     * Computes a CPF check digit.
     *
     * <p>Digits are weighted from {@code length + 1} down to 2. A remainder below 2 yields 0;
     * otherwise the digit is {@code 11 - remainder}.
     *
     * @param digits the digit string
     * @param length how many leading digits participate (9 or 10)
     * @return the check digit, 0–9
     */
    private int computeCpfDigit(String digits, int length) {
        int sum = 0;

        for (int i = 0; i < length; i++) {
            sum += (digits.charAt(i) - '0') * (length + 1 - i);
        }

        int remainder = sum % 11;

        return remainder < 2 ? 0 : 11 - remainder;
    }

    /**
     * Validates the two CNPJ check digits against the fixed weight arrays.
     *
     * @param original the value as supplied, echoed back in the exception
     * @param digits the extracted digits, exactly 14 characters
     * @throws InvalidCnpjException if all digits are equal or either check digit is wrong
     */
    private void validateCnpj(String original, String digits) {
        if (hasAllSameDigits(digits)) {
            throw new InvalidCnpjException(original, "all digits are identical");
        }

        int first = computeCnpjDigit(digits, new int[] {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2});
        int second = computeCnpjDigit(digits, new int[] {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2});

        if (digits.charAt(12) - '0' != first || digits.charAt(13) - '0' != second) {
            throw new InvalidCnpjException(original, "check digits do not match");
        }
    }

    /**
     * Computes a CNPJ check digit with the given weights.
     *
     * <p>Same remainder rule as the CPF: below 2 yields 0, otherwise {@code 11 - remainder}.
     *
     * @param digits the digit string
     * @param weights the per-position weights, whose length decides how many digits are used
     * @return the check digit, 0–9
     */
    private int computeCnpjDigit(String digits, int[] weights) {
        int sum = 0;

        for (int i = 0; i < weights.length; i++) {
            sum += (digits.charAt(i) - '0') * weights[i];
        }

        int remainder = sum % 11;

        return remainder < 2 ? 0 : 11 - remainder;
    }

    /**
     * Tells whether every digit is the same character.
     *
     * <p>Used to reject values such as {@code 11111111111}, which pass the check-digit arithmetic.
     *
     * @param digits the digit string, non-empty
     * @return {@code true} if the string contains a single distinct character
     */
    private boolean hasAllSameDigits(String digits) {
        return digits.chars().distinct().count() == 1;
    }
}
