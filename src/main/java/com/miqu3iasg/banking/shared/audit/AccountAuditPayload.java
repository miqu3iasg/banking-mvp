package com.miqu3iasg.banking.shared.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.SneakyThrows;

/**
 * JSON payload for account creation audit entries.
 *
 * @param accountNumber the accountNumber.
 * @param type the type.
 * @param status the status.
 * @param documentSuffix the documentSuffix.
 */
@Builder
public record AccountAuditPayload(
        String accountNumber, String type, String status, String documentSuffix) {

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
