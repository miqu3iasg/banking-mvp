package com.miqu3iasg.banking.boleto.gateway.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Request body for {@code POST /v1/charge/one-step} (Efí Bank Cobranças API).
 *
 * <p>Amount is represented in <strong>cents</strong> (integer), e.g. R$ 59.90 → 5990. Customer can
 * be a natural person (CPF) or a legal entity (CNPJ via juridical_person).
 *
 * @param items the items.
 * @param metadata the metadata.
 * @param payment the payment.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record EfiIssueBoletoRequest(List<Item> items, Metadata metadata, Payment payment) {

    /**
     * An item in the charge.
     *
     * @param name the item name
     * @param value the unit value in cents
     * @param amount the quantity
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(String name, int value, int amount) {}

    /**
     * Metadata for the charge.
     *
     * @param notificationUrl the webhook notification URL
     * @param customId a custom identifier
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Metadata(
            @JsonProperty("notification_url") String notificationUrl,
            @JsonProperty("custom_id") String customId) {}

    /**
     * Payment details.
     *
     * @param bankingBillet the boleto billing details
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Payment(@JsonProperty("banking_billet") BankingBillet bankingBillet) {}

    /**
     * Banking billet details.
     *
     * @param customer the customer information
     * @param expireAt the expiration date/time
     * @param message a message to the payer
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record BankingBillet(
            Customer customer, @JsonProperty("expire_at") String expireAt, String message) {}

    /**
     * Customer information.
     *
     * @param name the customer name
     * @param cpf the customer CPF (for natural persons)
     * @param juridicalPerson the juridical person info (for legal entities)
     * @param address the customer address
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Customer(
            String name,
            String cpf,
            @JsonProperty("juridical_person") JuridicalPerson juridicalPerson,
            Address address) {

        /**
         * Factory for CPF (natural person) customer.
         *
         * @param name the customer name
         * @param cpf the customer CPF
         * @param address the customer address
         * @return a new Customer for a natural person
         */
        public static Customer cpf(String name, String cpf, Address address) {
            return new Customer(name, cpf, null, address);
        }

        /**
         * Factory for CNPJ (legal entity) customer.
         *
         * @param corporateName the corporate name
         * @param cnpj the corporate CNPJ
         * @param address the customer address
         * @return a new Customer for a legal entity
         */
        public static Customer cnpj(String corporateName, String cnpj, Address address) {
            return new Customer(null, null, new JuridicalPerson(corporateName, cnpj), address);
        }
    }

    /**
     * Customer address.
     *
     * @param street the street name
     * @param number the street number
     * @param neighborhood the neighborhood
     * @param zipcode the zip code (CEP)
     * @param city the city
     * @param state the state (UF)
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Address(
            String street,
            String number,
            String neighborhood,
            String zipcode,
            String city,
            String state) {}

    /**
     * Juridical person (legal entity) information.
     *
     * @param corporateName the corporate name
     * @param cnpj the corporate CNPJ
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record JuridicalPerson(
            @JsonProperty("corporate_name") String corporateName, String cnpj) {}
}
