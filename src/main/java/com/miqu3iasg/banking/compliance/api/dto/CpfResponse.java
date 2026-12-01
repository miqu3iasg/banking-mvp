package com.miqu3iasg.banking.compliance.api.dto;

import java.time.Instant;

/**
 * Response DTO for CPF compliance validation.
 *
 * @param cpf the formatted CPF
 * @param name the name (mock)
 * @param registrationStatus the registration status (mock)
 * @param valid whether the CPF is valid
 * @param source the data source (mock)
 * @param queriedAt the instant the query was performed
 */
public record CpfResponse(
        String cpf,
        String name,
        String registrationStatus,
        boolean valid,
        String source,
        Instant queriedAt) {}
