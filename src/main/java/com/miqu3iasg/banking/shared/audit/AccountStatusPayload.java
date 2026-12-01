package com.miqu3iasg.banking.shared.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.SneakyThrows;

/** JSON payload for account status change audit entries. */
@Builder
public record AccountStatusPayload(String accountNumber, String status, String reason) {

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
