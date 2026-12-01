package com.miqu3iasg.banking.transaction.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.SneakyThrows;

/** JSON payload for transaction audit entries. */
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
    private static final ObjectMapper mapper = new ObjectMapper();

    /**
     * Serializes this payload to JSON.
     *
     * @return the JSON string
     */
    @SneakyThrows
    public String toJson() {
        return mapper.writeValueAsString(this);
    }
}
