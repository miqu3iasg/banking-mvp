package com.miqu3iasg.banking.transaction.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.SneakyThrows;

/**
 * JSON payload for transaction audit entries.
 *
 * @param transactionId the transactionId.
 * @param accountId the accountId.
 * @param counterpartAccountId the counterpartAccountId.
 * @param type the type.
 * @param status the status.
 * @param amount the amount.
 * @param currency the currency.
 * @param description the description.
 * @param referenceId the referenceId.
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

    /** The Mapper. */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * Serializes this payload to JSON.
     *
     * @return the JSON string
     */
    @SneakyThrows
    public String toJson() {
        return MAPPER.writeValueAsString(this);
    }
}
