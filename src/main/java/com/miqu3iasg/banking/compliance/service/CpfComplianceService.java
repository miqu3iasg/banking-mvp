package com.miqu3iasg.banking.compliance.service;

import com.miqu3iasg.banking.compliance.api.dto.CpfResponse;
import com.miqu3iasg.banking.compliance.document.DocumentValidator;
import io.micrometer.observation.annotation.Observed;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Service for CPF compliance validation.
 *
 * <p>Validates a CPF document number using {@link DocumentValidator} and returns a <strong>mock
 * response</strong>: the name, status and source are hardcoded, and no external service is called.
 * The {@code valid} flag is always {@code true} because validation failure throws before the
 * response is built.
 *
 * <p>Validation is CPF-only by contract, but the shared validator routes on digit count. A 14-digit
 * CNPJ therefore passes {@link DocumentValidator#validate(String)} and then fails the eleven-digit
 * check with an {@link IllegalArgumentException}, not a compliance exception.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CpfComplianceService {

    /** Mask applied to a validated CPF: {@code ###.###.###-##}. */
    private static final String CPF_FORMAT = "%s.%s.%s-%s";

    /** Placeholder name returned in every response. */
    private static final String MOCK_NAME = "Mock Name";

    /** Placeholder registration status returned in every response. */
    private static final String MOCK_STATUS = "REGULAR";

    /** Source marker identifying the response as synthetic. */
    private static final String MOCK_SOURCE = "MOCK";

    /** The {@code valid} flag of every successful response. */
    private static final boolean MOCK_ACTIVE = true;

    /** Digit count required after sanitisation. */
    private static final int CPF_EXPECTED_LENGTH = 11;

    /** Start of the first three-digit group in the formatted CPF. */
    private static final int CPF_BLOCK_1_START = 0;

    /** End (exclusive) of the first three-digit group. */
    private static final int CPF_BLOCK_1_END = 3;

    /** Start of the second three-digit group. */
    private static final int CPF_BLOCK_2_START = 3;

    /** End (exclusive) of the second three-digit group. */
    private static final int CPF_BLOCK_2_END = 6;

    /** Start of the third three-digit group. */
    private static final int CPF_BLOCK_3_START = 6;

    /** End (exclusive) of the third three-digit group. */
    private static final int CPF_BLOCK_3_END = 9;

    /** Start of the two check digits. */
    private static final int CPF_DIGIT_START = 9;

    /** End (exclusive) of the two check digits. */
    private static final int CPF_DIGIT_END = 11;

    /** Characters removed by {@link #sanitize(String)}; spaces are not included. */
    private static final String CPF_SANITIZE_REGEX = "[.\\-/]";

    /** Enforces the check-digit rules before the mock response is built. */
    private final DocumentValidator documentValidator;

    /**
     * Validates a CPF document number.
     *
     * <p>Delegates to {@link DocumentValidator#validate(String)}, then reformats the digits and
     * returns hardcoded data. Traced as {@code compliance.cpf-validate}.
     *
     * @param cpf the CPF to validate, may be masked, never {@code null}
     * @return a mock {@link CpfResponse} whose {@code valid} flag is always {@code true}
     * @throws com.miqu3iasg.banking.compliance.exception.InvalidCpfException if the CPF is invalid
     * @throws IllegalArgumentException if masking leaves a length other than 11, for example a
     *     14-digit CNPJ or a value containing spaces
     */
    @Observed(name = "compliance.cpf-validate", contextualName = "CpfComplianceService.validate")
    public CpfResponse validate(String cpf) {
        documentValidator.validate(cpf);

        String sanitized = sanitize(cpf);

        validateSanitizedLength(sanitized);

        log.info("CPF validated successfully (mock): {}", sanitized);

        return buildMockResponse(sanitized);
    }

    /**
     * Builds the synthetic response.
     *
     * @param sanitized the validated, eleven-digit CPF
     * @return a response with hardcoded name, status, source and the current instant
     */
    private CpfResponse buildMockResponse(String sanitized) {
        return new CpfResponse(
                formatCpf(sanitized),
                MOCK_NAME,
                MOCK_STATUS,
                MOCK_ACTIVE,
                MOCK_SOURCE,
                Instant.now());
    }

    /**
     * Formats eleven digits as {@code ###.###.###-##}.
     *
     * <p>The caller must have checked the length; shorter input would throw {@link
     * StringIndexOutOfBoundsException}.
     *
     * @param digits the sanitised CPF
     * @return the formatted CPF
     */
    private String formatCpf(String digits) {
        return CPF_FORMAT.formatted(
                digits.substring(CPF_BLOCK_1_START, CPF_BLOCK_1_END),
                digits.substring(CPF_BLOCK_2_START, CPF_BLOCK_2_END),
                digits.substring(CPF_BLOCK_3_START, CPF_BLOCK_3_END),
                digits.substring(CPF_DIGIT_START, CPF_DIGIT_END));
    }

    /**
     * Rejects sanitised values that are not exactly eleven digits.
     *
     * <p>Uses {@link IllegalArgumentException} rather than a compliance exception, so the caller
     * sees a generic 500-style failure instead of an {@code INVALID_CPF} fault.
     *
     * @param sanitized the sanitised CPF
     * @throws IllegalArgumentException if the length is not 11
     */
    private void validateSanitizedLength(String sanitized) {
        if (sanitized.length() != CPF_EXPECTED_LENGTH) {
            throw new IllegalArgumentException(
                    "Sanitized CPF must have exactly %d digits, but got %d."
                            .formatted(CPF_EXPECTED_LENGTH, sanitized.length()));
        }
    }

    /**
     * Removes the standard CPF mask characters.
     *
     * @param cpf the CPF as supplied by the caller
     * @return the value without {@code .}, {@code -} or {@code /}
     */
    private String sanitize(String cpf) {
        return cpf.replaceAll(CPF_SANITIZE_REGEX, "");
    }
}
