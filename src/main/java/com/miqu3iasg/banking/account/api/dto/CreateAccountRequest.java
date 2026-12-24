package com.miqu3iasg.banking.account.api.dto;

import com.miqu3iasg.banking.account.domain.AccountType;
import com.miqu3iasg.banking.account.exception.CustomerFaultCode;
import com.miqu3iasg.banking.shared.exception.InvalidRequestException;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.regex.Pattern;

/**
 * Request body for creating a new bank account.
 *
 * <p>Validity is enforced twice, in this order:
 *
 * <ol>
 *   <li>The compact constructor runs first, during Jackson deserialisation, and rejects blank
 *       fields and malformed e-mails with {@code InvalidRequestException}. That exception carries a
 *       {@code CUSTOMER_*} fault code whose status is {@code 422}, so these failures never produce
 *       the {@code 400} documented in the controller.
 *   <li>Bean Validation then re-checks the same fields; {@code MethodArgumentNotValidException} is
 *       also mapped to {@code 422 VALIDATION_ERROR}.
 * </ol>
 *
 * <p>The two e-mail checks disagree: the compact constructor uses {@link
 * #VALID_EMAIL_ADDRESS_REGEX} (ASCII only, 2–6 letter TLD), while {@code @Email} has its own
 * definition. A value accepted by the regex can still be rejected by {@code @Email}, so both must
 * pass.
 *
 * <p>{@code documentNumber} is only checked for blankness here. Its format (11 or 14 digits plus
 * check digits) is validated by the compliance module in {@code AccountService.openAccount}. There
 * is no length constraint, so a value longer than the 18-character column reaches the database and
 * surfaces as a {@code 409} — {@code AccountService} converts any {@code
 * DataIntegrityViolationException} into an "already exists" error.
 *
 * @param holderName the full name of the account holder, at most 255 characters
 * @param documentNumber the CPF or CNPJ document number; digits are expected but not enforced here
 * @param type the type of account ({@code CHECKING} or {@code SAVINGS})
 * @param email the account holder e-mail address, matched against {@link
 *     #VALID_EMAIL_ADDRESS_REGEX}
 */
@Schema(description = "Request body for creating a new bank account")
public record CreateAccountRequest(
        @Schema(description = "Full name of the account holder", example = "John Doe")
                @NotBlank(message = "holderName is required")
                @Size(max = 255, message = "holderName must not exceed 255 characters")
                String holderName,
        @Schema(description = "CPF or CNPJ document number (digits only)", example = "12345678901")
                @NotBlank(message = "documentNumber is required")
                String documentNumber,
        @Schema(description = "Type of account (e.g. CHECKING, SAVINGS)")
                @NotNull(message = "type is required")
                AccountType type,
        @Schema(description = "Account holder's email address", example = "john.doe@example.com")
                @NotBlank(message = "email is required")
                @Email(message = "email must be a valid address")
                String email) {

    /**
     * E-mail pattern enforced by the compact constructor: local part of ASCII
     * word/dot/percent/plus/ hyphen, {@code @}, ASCII domain labels, and a 2–6 letter TLD.
     * Case-insensitive, so upper-case input passes; internationalised addresses and longer TLDs do
     * not.
     */
    public static final Pattern VALID_EMAIL_ADDRESS_REGEX =
            Pattern.compile("^[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,6}$", Pattern.CASE_INSENSITIVE);

    /**
     * Rejects blank fields and malformed e-mails before bean validation runs.
     *
     * <p>Each blank field maps to a more specific code than the bean-validation message would:
     * holder name and null type use {@code CUSTOMER_INVALID_INPUT}, e-mail uses {@code
     * CUSTOMER_INVALID_EMAIL}, document number uses {@code CUSTOMER_INVALID_DOCUMENT}. The {@code
     * email.contains(" ")} test is redundant with the regex and only documents intent.
     *
     * @throws InvalidRequestException if any required field is null or blank, the e-mail does not
     *     match {@link #VALID_EMAIL_ADDRESS_REGEX}, or {@code type} is null
     */
    public CreateAccountRequest {
        requireNonBlank(
                holderName,
                "holderName must not be blank",
                CustomerFaultCode.CUSTOMER_INVALID_INPUT);
        requireNonBlank(email, "email must not be blank", CustomerFaultCode.CUSTOMER_INVALID_EMAIL);
        requireNonBlank(
                documentNumber,
                "documentNumber must not be blank",
                CustomerFaultCode.CUSTOMER_INVALID_DOCUMENT);

        if (email.contains(" ") || !VALID_EMAIL_ADDRESS_REGEX.matcher(email).matches()) {
            throw new InvalidRequestException(CustomerFaultCode.CUSTOMER_INVALID_EMAIL);
        }

        if (type == null) {
            throw new InvalidRequestException(
                    "accountType must not be null", CustomerFaultCode.CUSTOMER_INVALID_INPUT);
        }
    }

    /**
     * Throws when a required field is null or blank.
     *
     * @param value the field value to check
     * @param message the message carried by the exception
     * @param faultCode the fault code deciding the HTTP status, always {@code 422} here
     * @throws InvalidRequestException if {@code value} is null or blank
     */
    private static void requireNonBlank(String value, String message, CustomerFaultCode faultCode) {
        if (value == null || value.isBlank()) {
            throw new InvalidRequestException(message, faultCode);
        }
    }
}
