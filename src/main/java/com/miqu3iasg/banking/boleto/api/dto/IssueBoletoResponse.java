package com.miqu3iasg.banking.boleto.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.miqu3iasg.banking.boleto.domain.Boleto;
import com.miqu3iasg.banking.boleto.domain.BoletoStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Response DTO for boleto issuance and queries.
 *
 * @param id the boleto identifier
 * @param providerChargeId the provider charge ID
 * @param payerName the payer name
 * @param payerDocument the payer document (CPF/CNPJ)
 * @param amount the boleto amount
 * @param dueDate the due date
 * @param description the boleto description
 * @param barcode the boleto barcode
 * @param billetLink the public boleto link
 * @param pdfUrl the PDF URL
 * @param status the boleto status
 */
public record IssueBoletoResponse(
        UUID id,
        long providerChargeId,
        String payerName,
        String payerDocument,
        BigDecimal amount,
        @JsonFormat(pattern = "yyyy-MM-dd") LocalDate dueDate,
        String description,
        String barcode,
        String billetLink,
        String pdfUrl,
        BoletoStatus status) {

    /**
     * Creates a response from a {@link Boleto} entity.
     *
     * @param boleto the boleto entity, never {@code null}
     * @return a new {@link IssueBoletoResponse}
     */
    public static IssueBoletoResponse from(Boleto boleto) {
        return new IssueBoletoResponse(
                boleto.getId(),
                boleto.getProviderChargeId(),
                boleto.getPayerName(),
                boleto.getPayerDocument(),
                boleto.getAmount(),
                boleto.getDueDate(),
                boleto.getDescription(),
                boleto.getBarcode(),
                boleto.getBilletLink(),
                boleto.getPdfUrl(),
                boleto.getStatus());
    }
}
