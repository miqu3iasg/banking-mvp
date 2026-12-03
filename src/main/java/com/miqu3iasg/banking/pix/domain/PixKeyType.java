package com.miqu3iasg.banking.pix.domain;

/** Type of PIX key, per BACEN specification. */
public enum PixKeyType {
    /** The CPF. */
    CPF,
    /** The CNPJ. */
    CNPJ,
    /** The EMAIL. */
    EMAIL,
    /** The PHONE. */
    PHONE,
    /** The RANDOM. */
    RANDOM;

    /**
     * Parses a string into a {@link PixKeyType}.
     *
     * @param type the type string, never {@code null}
     * @return the corresponding {@link PixKeyType}
     * @throws IllegalArgumentException if the string does not match any type
     */
    public static PixKeyType fromString(String type) {
        try {
            return PixKeyType.valueOf(type.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid Pix key type: " + type);
        }
    }
}
