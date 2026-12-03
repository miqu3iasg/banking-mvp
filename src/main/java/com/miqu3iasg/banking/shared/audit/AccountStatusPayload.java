package com.miqu3iasg.banking.shared.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.SneakyThrows;

/**
 * JSON payload for account status change audit entries.
 *
 * @param accountNumber the accountNumber.
 * @param status the status.
 * @param reason the reason.
 */
@Builder
public record AccountStatusPayload(String accountNumber, String status, String reason) {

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
