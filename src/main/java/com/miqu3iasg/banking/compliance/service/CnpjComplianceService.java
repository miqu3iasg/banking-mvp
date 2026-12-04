package com.miqu3iasg.banking.compliance.service;

import com.miqu3iasg.banking.compliance.api.dto.CnpjResponse;
import com.miqu3iasg.banking.compliance.document.DocumentValidator;
import com.miqu3iasg.banking.compliance.gateway.ComplianceGateway;
import com.miqu3iasg.banking.compliance.mapper.CnpjResponseMapper;
import io.micrometer.observation.annotation.Observed;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

/**
 * Service for CNPJ compliance queries via BrasilAPI.
 *
 * <p>{@link #query(String)} validates the document, strips mask characters, then fetches company
 * data from the gateway.
 *
 * <p>The {@code @Cacheable} annotation on {@link #fetchFromCacheOrGateway(String)} is currently
 * inert: the method is {@code private} and is called from within the same bean, so Spring's proxy
 * never intercepts it. No CNPJ result is cached today; every call hits BrasilAPI. Caching would
 * only take effect if the method became public and was invoked through the proxy (or the call were
 * moved to another bean).
 *
 * <p>{@code sanitize} removes only {@code .}, {@code -} and {@code /}. The validator is more
 * permissive (it strips every non-digit), so an input containing spaces or parentheses can pass
 * validation and then fail the exact-length check.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CnpjComplianceService {

    /** Characters removed by {@link #sanitize(String)}; note that spaces are not included. */
    private static final String CNPJ_SANITIZE_REGEX = "[.\\-/]";

    /** Digit count required before the gateway call; CNPJs are always 14 digits. */
    private static final int CNPJ_EXPECTED_LENGTH = 14;

    /** Enforces the check-digit rules before any remote call. */
    private final DocumentValidator documentValidator;

    /** Performs the remote lookup. */
    private final ComplianceGateway complianceGateway;

    /** Maps the raw BrasilAPI record to the API DTO. */
    private final CnpjResponseMapper mapper;

    /**
     * Queries CNPJ compliance data.
     *
     * <p>Validation happens before sanitisation, so the failure for an invalid document is a
     * compliance exception rather than an HTTP error. The call is traced as {@code
     * compliance.cnpj-query}.
     *
     * @param cnpj the CNPJ to query, may be masked, never {@code null}
     * @return a {@link CnpjResponse} with company data
     * @throws com.miqu3iasg.banking.compliance.exception.InvalidCpfException if the value is blank
     *     or is not 11/14 digits
     * @throws com.miqu3iasg.banking.compliance.exception.InvalidCnpjException if it is a 14-digit
     *     value that fails the check digits
     * @throws IllegalArgumentException if the value contains non-mask, non-digit characters, so
     *     that sanitising leaves a length other than 14
     * @throws com.miqu3iasg.banking.compliance.exception.CnpjNotFoundException if BrasilAPI
     *     responds 404
     * @throws com.miqu3iasg.banking.compliance.exception.ComplianceServiceUnavailableException if
     *     BrasilAPI is unavailable
     */
    @Observed(name = "compliance.cnpj-query", contextualName = "CnpjComplianceService.query")
    public CnpjResponse query(String cnpj) {
        documentValidator.validate(cnpj);

        return fetchFromCacheOrGateway(sanitize(cnpj));
    }

    /**
     * Fetches CNPJ data from cache or gateway.
     *
     * <p>Despite the name and the {@code @Cacheable} annotation, nothing is cached (see the class
     * note): the method is private and self-invoked.
     *
     * @param sanitizedCnpj the sanitized CNPJ (digits only), never {@code null}
     * @return a {@link CnpjResponse} with company data
     * @throws IllegalArgumentException if the value is not exactly 14 digits
     */
    @Cacheable(value = "cnpj", key = "#sanitizedCnpj")
    private CnpjResponse fetchFromCacheOrGateway(String sanitizedCnpj) {
        if (sanitizedCnpj.length() != CNPJ_EXPECTED_LENGTH) {
            throw new IllegalArgumentException(
                    "Sanitized CNPJ must have exactly %d digits, but got %d."
                            .formatted(CNPJ_EXPECTED_LENGTH, sanitizedCnpj.length()));
        }

        log.info("Querying BrasilAPI for CNPJ: {}", sanitizedCnpj);

        var raw = complianceGateway.fetchCnpj(sanitizedCnpj);

        return mapper.toResponse(raw);
    }

    /**
     * Removes the standard CNPJ mask characters.
     *
     * <p>Only {@code .}, {@code -} and {@code /} are removed; other separators such as spaces are
     * left in place and later fail the length check.
     *
     * @param cnpj the CNPJ as supplied by the caller
     * @return the value without mask characters
     */
    private String sanitize(String cnpj) {
        return cnpj.replaceAll(CNPJ_SANITIZE_REGEX, "");
    }
}
