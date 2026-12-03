package com.miqu3iasg.banking.pix.api.dto;

/**
 * Request body for registering a PIX key.
 *
 * @param keyType the key type (CPF, CNPJ, EMAIL, PHONE, RANDOM)
 * @param keyValue the key value (required for non-RANDOM types)
 */
public record RegisterPixKeyRequest(String keyType, String keyValue) {}
