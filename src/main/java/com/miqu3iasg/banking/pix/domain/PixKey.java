package com.miqu3iasg.banking.pix.domain;

import com.miqu3iasg.banking.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Entity representing a PIX key in the {@code pix_keys} table.
 *
 * <p>A PIX key links an account to a key value (CPF, CNPJ, email, phone, or random key) that can be
 * used to receive PIX payments.
 *
 * <p>Extends {@link AuditableEntity} for audit columns.
 */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "pix_keys")
public class PixKey extends AuditableEntity {
    /** The Account. */
    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    /** The Type. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private PixKeyType type;

    /**
     * The key value itself — CPF digits, email address, phone in E.164, or random UUID. Max 77
     * chars per BACEN spec.
     */
    @Column(nullable = false, length = 77, updatable = false)
    private String value;

    /** The Status. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PixKeyStatus status;

    /**
     * Registers a new PIX key in ACTIVE status.
     *
     * @param accountId the account identifier
     * @param type the key type, never {@code null}
     * @param rawValue the raw key value, never {@code null}
     * @return a new {@link PixKey} instance
     */
    public static PixKey register(UUID accountId, PixKeyType type, String rawValue) {
        var key = new PixKey();
        key.accountId = accountId;
        key.type = type;
        key.value = normalize(type, rawValue);
        key.status = PixKeyStatus.ACTIVE;
        return key;
    }

    /** Deletes this key by marking it as DELETED. */
    public void delete() {
        this.status = PixKeyStatus.DELETED;
    }

    /**
     * Checks whether this key is active.
     *
     * @return {@code true} if the key is ACTIVE
     */
    public boolean isActive() {
        return status == PixKeyStatus.ACTIVE;
    }

    /**
     * Normalises key values to a canonical form before persistence.
     *
     * <p>CPF/CNPJ: strip punctuation; EMAIL: lowercase; PHONE: ensure + prefix.
     *
     * @param type the key type, never {@code null}
     * @param value the raw key value, never {@code null}
     * @return the normalised key value
     */
    private static String normalize(PixKeyType type, String value) {
        if (value == null) throw new IllegalArgumentException("PIX key value must not be null");
        return switch (type) {
            case CPF, CNPJ -> value.replaceAll("[^0-9]", "");

            case EMAIL -> value.trim().toLowerCase();
            case PHONE ->
                    value.trim().startsWith("+")
                            ? value.trim()
                            : "+" + value.trim().replaceAll("[^0-9]", "");
            case RANDOM -> value.trim();
        };
    }
}
