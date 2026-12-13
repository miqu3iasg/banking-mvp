package com.miqu3iasg.banking.transaction.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Request body of {@code POST /transactions/withdrawal}.
 *
 * <p>Bean Validation runs before the controller method: {@code accountId} and {@code amount} are
 * required, {@code amount} must be strictly positive, {@code currency} must be exactly three
 * characters, and {@code description} at most 255. The currency is only length-checked here; ISO
 * 4217 membership is enforced later by {@code Money.of}, which fails with {@code
 * InvalidCurrencyException} ({@code 400}). The balance check happens in the service, not here.
 *
 * @param accountId the account to debit, required
 * @param amount the amount to withdraw, required and strictly positive
 * @param currency the three-letter currency code, required and validated downstream
 * @param description optional free text, at most 255 characters
 */
@Schema(description = "Request body for a withdrawal operation")
public record WithdrawalRequest(
        @Schema(description = "ID of the account to debit")
                @NotNull(message = "accountId is required")
                UUID accountId,
        @Schema(description = "Amount to withdraw — must be strictly positive")
                @NotNull(message = "amount is required")
                @Positive(message = "amount must be positive")
                BigDecimal amount,
        @Schema(description = "ISO 4217 currency code", example = "BRL")
                @NotBlank(message = "currency is required")
                @Size(min = 3, max = 3, message = "currency must be a 3-letter ISO 4217 code")
                String currency,
        @Size(max = 255) String description) {}
