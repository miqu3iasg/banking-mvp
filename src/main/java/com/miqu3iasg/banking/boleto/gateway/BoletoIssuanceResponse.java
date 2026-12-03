package com.miqu3iasg.banking.boleto.gateway;

/**
 * Response from the provider for a boleto issuance.
 *
 * @param providerChargeId the provider charge ID
 * @param barcode the boleto barcode (linha digitável)
 * @param billetLink the public boleto link
 * @param pdfUrl the PDF URL
 */
public record BoletoIssuanceResponse(
        long providerChargeId, String barcode, String billetLink, String pdfUrl) {}
