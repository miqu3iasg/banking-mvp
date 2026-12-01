package com.miqu3iasg.banking.pix.gateway;

import com.miqu3iasg.banking.pix.domain.PixCharge;
import java.math.BigDecimal;

/**
 * Request for creating a PIX charge at the provider.
 *
 * @param txid the PIX transaction ID
 * @param amount the charge amount
 * @param payerName the payer name
 * @param payerCpfCnpj the payer CPF/CNPJ
 * @param pixKey the destination PIX key
 * @param expiresInSeconds the charge validity window in seconds
 */
public record PixChargeRequest(
        String txid,
        BigDecimal amount,
        String payerName,
        String payerCpfCnpj,
        String pixKey,
        int expiresInSeconds) {

    /**
     * Creates a request from a {@link PixCharge} entity.
     *
     * @param charge the PIX charge entity, never {@code null}
     * @param pixKey the destination PIX key
     * @param expiresInSeconds the charge validity window in seconds
     * @return a new {@link PixChargeRequest}
     */
    public static PixChargeRequest from(PixCharge charge, String pixKey, int expiresInSeconds) {
        return new PixChargeRequest(
                charge.getTxid(),
                charge.getAmount(),
                charge.getPayerName(),
                charge.getPayerCpfCnpj(),
                pixKey,
                expiresInSeconds);
    }
}
