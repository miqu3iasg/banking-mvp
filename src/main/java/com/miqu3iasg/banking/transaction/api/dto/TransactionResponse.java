package com.miqu3iasg.banking.transaction.api.dto;

import com.miqu3iasg.banking.transaction.domain.Transaction;
import com.miqu3iasg.banking.transaction.domain.TransactionStatus;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Serialized view of one ledger row, returned by the monetary endpoints and the statement.
 *
 * <p>It carries no balance and no hypermedia links. {@code amount} is the row's own amount, already
 * rounded by {@code Money} to four decimals; it is not a difference or a running total. {@code
 * status} is always {@code COMPLETED} because no code writes another state. {@code
 * counterpartAccountId} is set only on transfer legs, and {@code description} may be {@code null}
 * when the request omitted it.
 *
 * @param transactionId the ledger row id
 * @param accountId the account that owns this row
 * @param counterpartAccountId the other account of a transfer leg, else {@code null}
 * @param amount the row amount with the scale stored by {@code Money}
 * @param currency the ISO 4217 currency code
 * @param type the movement type, never {@code PIX} or {@code BOLETO} in stored rows
 * @param status the lifecycle state, always {@code COMPLETED} today
 * @param description the free text from the request, possibly {@code null}
 * @param createdAt the audit column's creation instant
 */
@Schema(description = "Representation of a completed transaction entry")
public record TransactionResponse(
        @Schema(description = "Unique transaction ID") UUID transactionId,
        @Schema(description = "Account that owns this ledger entry") UUID accountId,
        @Schema(description = "Counterpart account for transfers; null for deposits/withdrawals")
                UUID counterpartAccountId,
        @Schema(description = "Transaction amount", example = "250.00") BigDecimal amount,
        @Schema(description = "ISO 4217 currency code", example = "BRL") String currency,
        @Schema(description = "Type of movement") TransactionType type,
        @Schema(description = "Current lifecycle status") TransactionStatus status,
        @Schema(description = "Human-readable description") String description,
        @Schema(description = "UTC timestamp when this entry was created") Instant createdAt) {

    /**
     * Maps a persisted row to this view.
     *
     * <p>Nothing is transformed except the amount, which is split into its decimal and its ISO
     * code. The method neither persists nor locks, and copies absent values as {@code null}.
     *
     * @param transaction the row to map, never {@code null}
     * @return the response view
     */
    public static TransactionResponse from(Transaction transaction) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getAccountId(),
                transaction.getCounterpartAccountId(),
                transaction.getAmount().amount(),
                transaction.getAmount().currency().getCurrencyCode(),
                transaction.getType(),
                transaction.getStatus(),
                transaction.getDescription(),
                transaction.getCreatedAt());
    }
}
