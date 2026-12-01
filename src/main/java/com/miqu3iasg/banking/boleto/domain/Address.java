package com.miqu3iasg.banking.boleto.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Embedded address value object for boleto payer information. */
@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Address {
    /** The Street. */
    @Column(name = "street", nullable = false, length = 200)
    private String street;

    /** The Number. */
    @Column(name = "number", nullable = false, length = 20)
    private String number;

    /** The Neighborhood. */
    @Column(name = "neighborhood", nullable = false, length = 100)
    private String neighborhood;

    /** The Zipcode. */
    @Column(name = "zipcode", nullable = false, length = 8)
    private String zipcode;

    /** The City. */
    @Column(name = "city", nullable = false, length = 100)
    private String city;

    /** The State. */
    @Column(name = "state", nullable = false, length = 2)
    private String state;

    /**
     * Creates a new {@link Address} after validating all fields.
     *
     * <p>Zipcode is normalized to digits only.
     *
     * @param street the street name, never blank
     * @param number the street number, never blank
     * @param neighborhood the neighborhood, never blank
     * @param zipcode the zipcode (CEP), never blank
     * @param city the city, never blank
     * @param state the state (UF), never blank
     * @return a new {@link Address} instance
     */
    public static Address of(
            String street,
            String number,
            String neighborhood,
            String zipcode,
            String city,
            String state) {
        if (street == null || street.isBlank())
            throw new IllegalArgumentException("street is required");
        if (number == null || number.isBlank())
            throw new IllegalArgumentException("number is required");
        if (neighborhood == null || neighborhood.isBlank())
            throw new IllegalArgumentException("neighborhood is required");
        if (zipcode == null || zipcode.isBlank())
            throw new IllegalArgumentException("zipcode is required");
        if (city == null || city.isBlank()) throw new IllegalArgumentException("city is required");
        if (state == null || state.isBlank())
            throw new IllegalArgumentException("state is required");

        var address = new Address();
        address.street = street;
        address.number = number;
        address.neighborhood = neighborhood;
        address.zipcode = zipcode.replaceAll("[^0-9]", "");
        address.city = city;
        address.state = state;
        return address;
    }
}
