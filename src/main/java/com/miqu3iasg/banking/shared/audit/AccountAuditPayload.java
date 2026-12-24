package com.miqu3iasg.banking.shared.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.SneakyThrows;

/**
 * JSON payload stored in the {@code after_data} column when an account is created.
 *
 * <p>Lives in {@code shared} because the shared audit entity must not depend on the {@code account}
 * module; the caller fills the fields and serialises the record itself.
 *
 * <p>The payload is serialised with a private {@link ObjectMapper}, not the application's {@code
 * ObjectMapper} bean, so the output is unaffected by Jackson configuration. Only strings are
 * stored, so no date/time handling is involved.
 *
 * @param accountNumber the account number, used in the human-readable description as well
 * @param type the account type name
 * @param status the status at creation time; always {@code "ACTIVE"} as written by {@code
 *     AuditService}
 * @param documentSuffix the masked document suffix, never the full document
 */
@Builder
public record AccountAuditPayload(
        String accountNumber, String type, String status, String documentSuffix) {

    /** Dedicated mapper; avoids depending on the application's Jackson configuration. */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * Serializes this payload to JSON.
     *
     * <p>Never returns {@code null} for a well-formed record. A Jackson failure surfaces as a
     * runtime exception through {@code @SneakyThrows}, which the caller may treat as an audit
     * failure.
     *
     * @return the JSON string
     */
    @SneakyThrows
    public String toJson() {
        return MAPPER.writeValueAsString(this);
    }
}
