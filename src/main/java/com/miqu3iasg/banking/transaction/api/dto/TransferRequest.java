package com.miqu3iasg.banking.transaction.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Request body of {@code POST /transactions/transfer}.
 *
 * <p>Bean Validation runs before the controller method: both account ids and the amount are
 * required, {@code amount} must be strictly positive, {@code currency} must be exactly three
 * characters, and {@code description} at most 255. The currency is only length-checked here; ISO
 * 4217 membership and the match against each account's currency are checked later by {@code Money},
 * so an unknown code fails with {@code InvalidCurrencyException} ({@code 400}) and a mismatched one
 * with {@code CurrencyMismatchException} ({@code 422}).
 *
 * <p>Two rules deliberately pass this validation: equal origin and destination, rejected by {@code
 * Transaction.transfer} with {@code SameAccountTransferException} ({@code 400}), and an amount
 * above the origin balance, rejected by the service with {@code InsufficientFundsException} ({@code
 * 422}).
 *
 * @param originAccountId the account debited and ownership-checked, required
 * @param destinationAccountId the account credited, required and allowed to belong to another user
 * @param amount the amount moved from origin to destination, required and strictly positive
 * @param currency the three-letter currency code, required and validated downstream
 * @param description optional free text, at most 255 characters
 */
@Schema(description = "Request body for an internal account-to-account transfer")
public record TransferRequest(
        @Schema(description = "Source account ID") @NotNull(message = "originAccountId is required")
                UUID originAccountId,
        @Schema(description = "Destination account ID")
                @NotNull(message = "destinationAccountId is required")
                UUID destinationAccountId,
        @Schema(description = "Transfer amount — must be strictly positive")
                @NotNull(message = "amount is required")
                @Positive(message = "amount must be positive")
                BigDecimal amount,
        @Schema(description = "ISO 4217 currency code", example = "BRL")
                @NotBlank(message = "currency is required")
                @Size(min = 3, max = 3, message = "currency must be a 3-letter ISO 4217 code")
                String currency,
        @Size(max = 255) String description) {}
