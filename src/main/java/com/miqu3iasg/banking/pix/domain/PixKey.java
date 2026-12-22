package com.miqu3iasg.banking.pix.domain;

import com.miqu3iasg.banking.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.Locale;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * A PIX key registered for an account, persisted in the {@code pix_keys} table.
 *
 * <p>A key links an account to one key value — CPF, CNPJ, email, phone or random (EVP) — that can
 * receive PIX payments. Values are normalised once, in {@link #register}, and are immutable
 * afterwards, together with the key type and the owning account.
 *
 * <p>Deletion is a soft delete: {@link #delete} only changes the status to {@code DELETED}, so the
 * row stays for audit. A partial unique index covers the value of {@code ACTIVE} rows only, so the
 * same value can be registered again after deletion, while two active keys can never share a value.
 *
 * <p>This aggregate performs no provider calls. Registering or deleting an EVP key at Efí Bank is
 * done by {@code PixKeyService} around these methods.
 */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "pix_keys")
public class PixKey extends AuditableEntity {
    /** Account that owns the key; mapped as a raw id, not a JPA association. */
    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    /** Key type, stored as the enum name and immutable after creation. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private PixKeyType type;

    /**
     * Normalised key value, unique among {@code ACTIVE} keys and immutable after creation. The
     * column accepts at most 77 characters per the BACEN specification; the normalisation rules are
     * applied by {@link #register}.
     */
    @Column(nullable = false, length = 77, updatable = false)
    private String value;

    /** Lifecycle state: {@code ACTIVE} while usable, {@code DELETED} after a soft delete. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PixKeyStatus status;

    /**
     * Registers a new key in {@code ACTIVE} status.
     *
     * <p>The raw value is normalised according to the key type (see {@link #normalize}); the result
     * is stored as given otherwise. This method performs no format, length or check-digit
     * validation and no uniqueness check: uniqueness among active keys is enforced by the database
     * partial unique index and, before that, by {@code PixKeyService}.
     *
     * @param accountId the account identifier
     * @param type the key type, never {@code null}
     * @param rawValue the raw key value, never {@code null}
     * @return a new transient key instance
     * @throws IllegalArgumentException if the raw value is {@code null}
     */
    public static PixKey register(UUID accountId, PixKeyType type, String rawValue) {
        var key = new PixKey();
        key.accountId = accountId;
        key.type = type;
        key.value = normalize(type, rawValue);
        key.status = PixKeyStatus.ACTIVE;
        return key;
    }

    /**
     * Soft-deletes this key by changing its status to {@code DELETED}.
     *
     * <p>No provider call is made here; for EVP keys, {@code PixKeyService#deleteKey} removes the
     * key at Efí Bank/BACEN DICT before calling this method. No exception is raised when the key is
     * already deleted.
     */
    public void delete() {
        this.status = PixKeyStatus.DELETED;
    }

    /**
     * Checks whether this key is active.
     *
     * @return {@code true} if the key is {@code ACTIVE}
     */
    public boolean isActive() {
        return status == PixKeyStatus.ACTIVE;
    }

    /**
     * Normalises key values to a canonical form before persistence.
     *
     * <p>Rules per type:
     *
     * <ul>
     *   <li>CPF and CNPJ: remove every non-digit character;
     *   <li>EMAIL: trim and lowercase;
     *   <li>PHONE: trim; when the trimmed value already starts with {@code +} it is kept as-is
     *       (punctuation included), otherwise every non-digit is removed and {@code +} is
     *       prepended;
     *   <li>RANDOM: trim only.
     * </ul>
     *
     * @param type the key type, never {@code null}
     * @param value the raw key value, never {@code null}
     * @return the normalised key value
     * @throws IllegalArgumentException if the value is {@code null}
     */
    private static String normalize(PixKeyType type, String value) {
        if (value == null) throw new IllegalArgumentException("PIX key value must not be null");
        return switch (type) {
            case CPF, CNPJ -> value.replaceAll("[^0-9]", "");

            case EMAIL -> value.trim().toLowerCase(Locale.ROOT);
            case PHONE ->
                    value.trim().startsWith("+")
                            ? value.trim()
                            : "+" + value.trim().replaceAll("[^0-9]", "");
            case RANDOM -> value.trim();
        };
    }
}
