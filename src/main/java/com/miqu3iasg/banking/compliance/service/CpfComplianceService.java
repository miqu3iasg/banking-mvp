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
 * <p>Validates a CPF document number using {@link DocumentValidator} and returns a mock response
 * with formatted CPF and placeholder data.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CpfComplianceService {

    /** The Cpf Format. */
    private static final String CPF_FORMAT = "%s.%s.%s-%s";

    /** The Mock Name. */
    private static final String MOCK_NAME = "Mock Name";

    /** The Mock Status. */
    private static final String MOCK_STATUS = "REGULAR";

    /** The Mock Source. */
    private static final String MOCK_SOURCE = "MOCK";

    /** The True. */
    private static final boolean MOCK_ACTIVE = true;

    /** The Cpf Expected Length. */
    private static final int CPF_EXPECTED_LENGTH = 11;

    /** The Cpf Block 1 Start. */
    private static final int CPF_BLOCK_1_START = 0;

    /** The Cpf Block 1 End. */
    private static final int CPF_BLOCK_1_END = 3;

    /** The Cpf Block 2 Start. */
    private static final int CPF_BLOCK_2_START = 3;

    /** The Cpf Block 2 End. */
    private static final int CPF_BLOCK_2_END = 6;

    /** The Cpf Block 3 Start. */
    private static final int CPF_BLOCK_3_START = 6;

    /** The Cpf Block 3 End. */
    private static final int CPF_BLOCK_3_END = 9;

    /** The Cpf Digit Start. */
    private static final int CPF_DIGIT_START = 9;

    /** The Cpf Digit End. */
    private static final int CPF_DIGIT_END = 11;

    /** The Cpf Sanitize Regex. */
    private static final String CPF_SANITIZE_REGEX = "[.\\-/]";

    /** The Document Validator. */
    private final DocumentValidator documentValidator;

    /**
     * Validates a CPF document number.
     *
     * <p>Delegates to {@link DocumentValidator#validate(String)} and returns a mock response with
     * the formatted CPF.
     *
     * @param cpf the CPF to validate, never {@code null}
     * @return a {@link CpfResponse} with validation result
     */
    @Observed(name = "compliance.cpf-validate", contextualName = "CpfComplianceService.validate")
    public CpfResponse validate(String cpf) {
        documentValidator.validate(cpf);

        String sanitized = sanitize(cpf);

        validateSanitizedLength(sanitized);

        log.info("CPF validated successfully (mock): {}", sanitized);

        return buildMockResponse(sanitized);
    }

    private CpfResponse buildMockResponse(String sanitized) {
        return new CpfResponse(
                formatCpf(sanitized),
                MOCK_NAME,
                MOCK_STATUS,
                MOCK_ACTIVE,
                MOCK_SOURCE,
                Instant.now());
    }

    private String formatCpf(String digits) {
        return CPF_FORMAT.formatted(
                digits.substring(CPF_BLOCK_1_START, CPF_BLOCK_1_END),
                digits.substring(CPF_BLOCK_2_START, CPF_BLOCK_2_END),
                digits.substring(CPF_BLOCK_3_START, CPF_BLOCK_3_END),
                digits.substring(CPF_DIGIT_START, CPF_DIGIT_END));
    }

    private void validateSanitizedLength(String sanitized) {
        if (sanitized.length() != CPF_EXPECTED_LENGTH) {
            throw new IllegalArgumentException(
                    "Sanitized CPF must have exactly %d digits, but got %d."
                            .formatted(CPF_EXPECTED_LENGTH, sanitized.length()));
        }
    }

    private String sanitize(String cpf) {
        return cpf.replaceAll(CPF_SANITIZE_REGEX, "");
    }
}
