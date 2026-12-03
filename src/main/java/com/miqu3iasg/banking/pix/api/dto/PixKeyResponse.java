package com.miqu3iasg.banking.pix.api.dto;

import com.miqu3iasg.banking.pix.domain.PixKey;

/**
 * Response DTO for PIX key queries.
 *
 * @param id the key identifier
 * @param accountId the owning account identifier
 * @param keyType the key type (CPF, CNPJ, EMAIL, PHONE, RANDOM)
 * @param keyValue the key value
 * @param status the key status (ACTIVE, DELETED)
 * @param createdAt the creation timestamp
 * @param updatedAt the last update timestamp
 */
public record PixKeyResponse(
        String id,
        String accountId,
        String keyType,
        String keyValue,
        String status,
        String createdAt,
        String updatedAt) {

    /**
     * Creates a response from a {@link PixKey} entity.
     *
     * @param source the PIX key entity, never {@code null}
     * @return a new {@link PixKeyResponse}
     */
    public static PixKeyResponse from(PixKey source) {
        return new PixKeyResponse(
                source.getId().toString(),
                source.getAccountId().toString(),
                source.getType().name(),
                source.getValue(),
                source.getStatus().name(),
                source.getCreatedAt().toString(),
                source.getUpdatedAt().toString());
    }
}
