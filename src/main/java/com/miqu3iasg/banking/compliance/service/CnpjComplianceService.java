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
 * <p>Validates a CNPJ document number, then queries the compliance gateway for company data.
 * Results are cached in the {@code cnpj} cache.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CnpjComplianceService {

    /** The Cnpj Sanitize Regex. */
    private static final String CNPJ_SANITIZE_REGEX = "[.\\-/]";

    /** The Cnpj Expected Length. */
    private static final int CNPJ_EXPECTED_LENGTH = 14;

    /** The Document Validator. */
    private final DocumentValidator documentValidator;

    /** The Compliance Gateway. */
    private final ComplianceGateway complianceGateway;

    /** The Mapper. */
    private final CnpjResponseMapper mapper;

    /**
     * Queries CNPJ compliance data.
     *
     * <p>Validates the CNPJ format, then fetches company data from the gateway (with caching).
     *
     * @param cnpj the CNPJ to query, never {@code null}
     * @return a {@link CnpjResponse} with company data
     */
    @Observed(name = "compliance.cnpj-query", contextualName = "CnpjComplianceService.query")
    public CnpjResponse query(String cnpj) {
        documentValidator.validate(cnpj);

        return fetchFromCacheOrGateway(sanitize(cnpj));
    }

    /**
     * Fetches CNPJ data from cache or gateway.
     *
     * @param sanitizedCnpj the sanitized CNPJ (digits only), never {@code null}
     * @return a {@link CnpjResponse} with company data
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

    private String sanitize(String cnpj) {
        return cnpj.replaceAll(CNPJ_SANITIZE_REGEX, "");
    }
}
