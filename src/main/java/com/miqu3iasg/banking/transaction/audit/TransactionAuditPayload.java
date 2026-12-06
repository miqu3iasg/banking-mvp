package com.miqu3iasg.banking.transaction.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.SneakyThrows;

/**
 * JSON snapshot of a transaction, stored in {@code shared_audit_log.after_data}.
 *
 * <p>Every component is a string so the snapshot does not depend on the entity's types: UUIDs keep
 * their canonical form, the amount keeps the scale of {@code BigDecimal.toPlainString()}, and the
 * enums keep their names. {@code null} components are serialized as JSON {@code null}.
 *
 * <p>Only the record components are written; the static {@code MAPPER} is a plain {@code
 * ObjectMapper}, not the application's configured mapper.
 *
 * @param transactionId the transaction identifier
 * @param accountId the account the row belongs to
 * @param counterpartAccountId the other account of a transfer leg, or {@code null}
 * @param type the {@code TransactionType} name
 * @param status the {@code TransactionStatus} name
 * @param amount the amount as a plain decimal string
 * @param currency the ISO 4217 currency code
 * @param description the transaction description, or {@code null}
 * @param referenceId the transfer correlation id, or {@code null}
 */
@Builder
public record TransactionAuditPayload(
        String transactionId,
        String accountId,
        String counterpartAccountId,
        String type,
        String status,
        String amount,
        String currency,
        String description,
        String referenceId) {

    /** Mapper used only by {@link #toJson()}; it has no application modules or configuration. */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * Serializes this payload to JSON.
     *
     * <p>{@link lombok.SneakyThrows} lets {@link
     * com.fasterxml.jackson.core.JsonProcessingException} escape without being declared. With only
     * string components the write cannot realistically fail, but a failure would propagate to the
     * caller as an unchecked exception.
     *
     * @return the JSON object as a string
     */
    @SneakyThrows
    public String toJson() {
        return MAPPER.writeValueAsString(this);
    }
}
