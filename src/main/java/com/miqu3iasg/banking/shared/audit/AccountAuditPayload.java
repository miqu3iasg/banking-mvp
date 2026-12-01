package com.miqu3iasg.banking.shared.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.SneakyThrows;

/** JSON payload for account creation audit entries. */
@Builder
public record AccountAuditPayload(
        String accountNumber, String type, String status, String documentSuffix) {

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
