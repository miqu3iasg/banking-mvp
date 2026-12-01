package com.miqu3iasg.banking.boleto.gateway;

import com.miqu3iasg.banking.boleto.domain.Address;
import com.miqu3iasg.banking.boleto.domain.Boleto;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Request for issuing a boleto at the provider.
 *
 * @param payerName the payer name
 * @param payerDocument the payer document (CPF/CNPJ)
 * @param payerAddress the payer address
 * @param amount the boleto amount
 * @param dueDate the due date
 * @param description the boleto description
 * @param notificationUrl the webhook notification URL
 */
public record BoletoIssuanceRequest(
        String payerName,
        String payerDocument,
        Address payerAddress,
        BigDecimal amount,
        LocalDate dueDate,
        String description,
        String notificationUrl) {

    /**
     * Creates a request from a {@link Boleto} entity.
     *
     * @param boleto the boleto entity, never {@code null}
     * @param document the normalized payer document
     * @param notificationUrl the webhook notification URL
     * @return a new {@link BoletoIssuanceRequest}
     */
    public static BoletoIssuanceRequest from(
            Boleto boleto, String document, String notificationUrl) {
        return new BoletoIssuanceRequest(
                boleto.getPayerName(),
                document,
                boleto.getPayerAddress(),
                boleto.getAmount(),
                boleto.getDueDate(),
                boleto.getDescription(),
                notificationUrl);
    }
}
