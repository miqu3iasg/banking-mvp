package com.miqu3iasg.banking.compliance.api.dto;

import java.util.List;

/**
 * Response DTO for CNPJ compliance queries.
 *
 * @param cnpj the CNPJ number
 * @param branchType the branch type description
 * @param legalName the legal name (razao social)
 * @param tradeName the trade name (nome fantasia)
 * @param registrationStatus the registration status description
 * @param registrationStatusDate the registration status date
 * @param registrationStatusReason the registration status reason description
 * @param legalNatureCode the legal nature code
 * @param legalNature the legal nature description
 * @param activityStartDate the activity start date
 * @param primaryActivityCode the primary CNAE code
 * @param primaryActivityDescription the primary CNAE description
 * @param secondaryActivities the list of secondary CNAE activities
 * @param address the registered address
 * @param phone1 the primary phone number
 * @param phone2 the secondary phone number
 * @param fax the fax number
 * @param shareCapital the declared share capital
 * @param companySize the company size
 * @param simplesNacional whether opted into Simples Nacional
 * @param mei whether opted into MEI
 * @param email the contact email
 * @param partners the list of partners (QSA)
 */
public record CnpjResponse(
        String cnpj,
        String branchType,
        String legalName,
        String tradeName,
        String registrationStatus,
        String registrationStatusDate,
        String registrationStatusReason,
        Integer legalNatureCode,
        String legalNature,
        String activityStartDate,
        Long primaryActivityCode,
        String primaryActivityDescription,
        List<SecondaryActivity> secondaryActivities,
        Address address,
        String phone1,
        String phone2,
        String fax,
        Double shareCapital,
        String companySize,
        Boolean simplesNacional,
        Boolean mei,
        String email,
        List<Partner> partners) {

    /**
     * A secondary CNAE activity.
     *
     * @param code the CNAE code
     * @param description the CNAE description
     */
    public record SecondaryActivity(Long code, String description) {}

    /**
     * The registered address.
     *
     * @param street the street name
     * @param number the street number
     * @param complement the address complement
     * @param neighborhood the neighborhood
     * @param zipCode the zip code (CEP)
     * @param state the state (UF)
     * @param city the city
     * @param ibgeCityCode the IBGE city code
     */
    public record Address(
            String street,
            String number,
            String complement,
            String neighborhood,
            String zipCode,
            String state,
            String city,
            Integer ibgeCityCode) {}

    /**
     * A partner, shareholder, or administrator (QSA entry).
     *
     * @param partnerType the partner type code
     * @param name the partner name
     * @param taxId the partner tax ID (CPF/CNPJ)
     * @param qualificationCode the qualification code
     * @param qualification the qualification description
     * @param joinDate the join date
     * @param ageRange the age range
     * @param legalRepresentativeName the legal representative name
     * @param legalRepresentativeTaxId the legal representative tax ID
     */
    public record Partner(
            Integer partnerType,
            String name,
            String taxId,
            Integer qualificationCode,
            String qualification,
            String joinDate,
            String ageRange,
            String legalRepresentativeName,
            String legalRepresentativeTaxId) {}
}
