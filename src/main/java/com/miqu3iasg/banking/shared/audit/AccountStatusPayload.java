package com.miqu3iasg.banking.shared.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.SneakyThrows;

/**
 * JSON payload stored in the {@code before_data}/{@code after_data} columns when an account status
 * changes.
 *
 * <p>The before snapshot carries only the number and the previous status; the after snapshot also
 * carries the reason. Both are serialised with a private {@link ObjectMapper}, not the
 * application's bean.
 *
 * @param accountNumber the account number
 * @param status the status captured in that snapshot
 * @param reason the change reason; present only in the after snapshot
 */
@Builder
public record AccountStatusPayload(String accountNumber, String status, String reason) {

    /** Dedicated mapper; avoids depending on the application's Jackson configuration. */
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
