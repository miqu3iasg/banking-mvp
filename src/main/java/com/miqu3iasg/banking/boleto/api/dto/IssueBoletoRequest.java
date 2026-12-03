package com.miqu3iasg.banking.boleto.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.miqu3iasg.banking.boleto.domain.Address;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Request body for issuing a boleto.
 *
 * @param accountId the account identifier
 * @param payerName the payer name, never blank
 * @param payerDocument the payer CPF/CNPJ, never blank
 * @param amount the boleto amount, must be at least 0.01 with at most 2 decimal places
 * @param dueDate the due date, must be in the future
 * @param description the boleto description, max 255 characters
 * @param address the payer address, never {@code null}
 */
public record IssueBoletoRequest(
        @NotNull(message = "Account ID is required") UUID accountId,
        @NotBlank(message = "Payer name is required") String payerName,
        @NotBlank(message = "Payer document (CPF or CNPJ) is required") String payerDocument,
        @NotNull(message = "Amount is required")
                @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
                @Digits(
                        integer = 13,
                        fraction = 2,
                        message = "Amount must have at most 2 decimal places")
                BigDecimal amount,
        @NotNull(message = "Due date is required")
                @Future(message = "Due date must be in the future")
                @JsonFormat(pattern = "yyyy-MM-dd")
                LocalDate dueDate,
        @NotBlank(message = "Description is required")
                @Size(max = 255, message = "Description must not exceed 255 characters")
                String description,
        @NotNull(message = "Address is required") @Valid AddressRequest address) {

    /**
     * Payer address details.
     *
     * @param street the street name
     * @param number the street number
     * @param neighborhood the neighborhood
     * @param zipcode the zipcode (CEP), exactly 8 digits
     * @param city the city
     * @param state the state (UF), exactly 2 uppercase letters
     */
    public record AddressRequest(
            @NotBlank(message = "Street is required") @Size(max = 200) String street,
            @NotBlank(message = "Number is required") @Size(max = 20) String number,
            @NotBlank(message = "Neighborhood is required") @Size(max = 100) String neighborhood,
            @NotBlank(message = "Zipcode is required")
                    @Pattern(regexp = "\\d{8}", message = "Zipcode must be 8 digits")
                    String zipcode,
            @NotBlank(message = "City is required") @Size(max = 100) String city,
            @NotBlank(message = "State is required")
                    @Pattern(
                            regexp = "[A-Z]{2}",
                            message = "State must be a 2-letter Brazilian UF (e.g. SP)")
                    String state) {

        /**
         * Converts this request DTO to a domain {@link Address}.
         *
         * @return a new domain {@link Address}
         */
        public Address toDomain() {
            return Address.of(street, number, neighborhood, zipcode, city, state);
        }
    }
}
