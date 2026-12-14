package com.miqu3iasg.banking.pix.domain;

import com.miqu3iasg.banking.pix.exception.InvalidPixStateTransitionException;
import com.miqu3iasg.banking.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * A PIX immediate charge (cobrança imediata) persisted in the {@code pix_charges} table.
 *
 * <p>A charge belongs to one account and moves through {@link PixChargeStatus}: it is created
 * {@code PENDING} and may become {@code PAID}, {@code CANCELLED} or {@code EXPIRED} exactly once.
 * Every transition is guarded by {@link #requireCanTransitionTo}, so a terminal charge cannot
 * change again. The provider response is attached after creation through {@link
 * #enrichWithProviderData}, before the entity is first saved.
 *
 * <p>The {@code txid} identifies the charge at the PSP and in webhook events. BACEN defines it as
 * 26–35 uppercase alphanumeric characters; {@code PixService} generates a 26-character value from a
 * random UUID. This class only rejects a blank txid, so the column length ({@code VARCHAR(35)}) and
 * its unique index are the remaining enforcement. The column is mapped {@code updatable = false}; a
 * txid changed on an already-persisted entity is not written back.
 *
 * <p>The amount is stored as {@code NUMERIC(19,4)} and must be strictly positive. Optimistic
 * locking comes from the inherited {@code version} column; no pessimistic lock is taken on this
 * entity.
 *
 * <p>Construct through {@link #create}; the protected no-arg constructor exists only for JPA.
 */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "pix_charges",
        indexes = {
            @Index(name = "idx_pix_charges_txid", columnList = "txid", unique = true),
            @Index(name = "idx_pix_charges_account_date", columnList = "account_id, created_at"),
            // Partial index on expires_at WHERE status='PENDING' is defined in Flyway V3 migration
            // because JPA @Index does not support partial index predicates.
        })
public class PixCharge extends AuditableEntity {

    /**
     * PSP-side identifier of the charge, unique across all charges and immutable after creation.
     * BACEN allows 26–35 alphanumeric characters; the column accepts at most 35 and no length or
     * character validation is performed here.
     */
    @Column(unique = true, nullable = false, length = 35, updatable = false)
    private String txid;

    /** Account that receives the payment; mapped as a raw id, not a JPA association. */
    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    /** Charge amount, stored as {@code NUMERIC(19,4)} and required to be strictly positive. */
    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    /** Optional payer name supplied by the caller; the column accepts at most 200 characters. */
    @Column(name = "payer_name", length = 200)
    private String payerName;

    /**
     * Optional payer CPF or CNPJ, stored exactly as supplied: no digit stripping or check-digit
     * validation happens here, and the column accepts at most 14 characters.
     */
    @Column(name = "payer_cpf_cnpj", length = 14)
    private String payerCpfCnpj;

    /**
     * Location URL of the QR code returned by the provider, stored in a {@code TEXT} column. It is
     * the provider's {@code loc.location} (or {@code location}) field, not the EMV payload itself.
     */
    @Column(name = "qr_code", columnDefinition = "TEXT")
    private String qrCode;

    /**
     * PIX Copia e Cola payload returned by the provider ({@code pixCopiaECola}), stored as-is in a
     * {@code TEXT} column.
     */
    @Column(name = "copy_paste", columnDefinition = "TEXT")
    private String copyPaste;

    /** Lifecycle state, stored as the enum name; always initialised by {@link #create}. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PixChargeStatus status;

    /**
     * Instant after which the charge is considered expired, computed at creation as the current
     * time plus the requested lifetime. The expiration scheduler queries pending charges past this
     * instant.
     */
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /** Payment instant received from the provider; {@code null} until the charge is paid. */
    @Column(name = "paid_at")
    private Instant paidAt;

    /**
     * Creates a {@code PENDING} charge that is not persisted yet.
     *
     * <p>Validates only the amount (strictly positive), the txid (not blank) and the lifetime
     * (strictly positive); the account id and the txid format are not checked. The expiry instant
     * is derived from the system clock at call time.
     *
     * @param accountId the account that will receive the payment
     * @param amount the charge amount, must be strictly positive
     * @param payerName the optional payer name
     * @param payerCpfCnpj the optional payer CPF or CNPJ, stored as supplied
     * @param txid the PSP identifier, must not be blank
     * @param expiresInSeconds the charge lifetime in seconds, must be strictly positive
     * @return a new transient charge in {@link PixChargeStatus#PENDING}
     * @throws IllegalArgumentException if the amount is {@code null} or not positive, the txid is
     *     {@code null} or blank, or the lifetime is not positive
     */
    public static PixCharge create(
            UUID accountId,
            BigDecimal amount,
            String payerName,
            String payerCpfCnpj,
            String txid,
            int expiresInSeconds) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "PIX charge amount must be positive, got: " + amount);
        }

        if (txid == null || txid.isBlank()) {
            throw new IllegalArgumentException("txid is required and must not be blank");
        }

        if (expiresInSeconds <= 0) {
            throw new IllegalArgumentException(
                    "expiresInSeconds must be positive, got: " + expiresInSeconds);
        }

        var charge = new PixCharge();
        charge.txid = txid;
        charge.accountId = accountId;
        charge.amount = amount;
        charge.payerName = payerName;
        charge.payerCpfCnpj = payerCpfCnpj;
        charge.status = PixChargeStatus.PENDING;
        charge.expiresAt = Instant.now().plusSeconds(expiresInSeconds);
        return charge;
    }

    /**
     * Replaces the txid and attaches the provider's QR code location and copy-and-paste payload.
     *
     * <p>Intended for the transient charge returned by {@link #create}, before the first save; the
     * production path and the tests follow that order. No validation or status change happens, and
     * existing values are overwritten. Because {@code txid} maps an {@code updatable = false}
     * column, calling this on an already-persisted entity updates only the in-memory state.
     *
     * @param txidValue the txid confirmed by the provider
     * @param qrCodeValue the provider location URL of the QR code
     * @param copyPasteValue the provider copy-and-paste payload
     */
    public void enrichWithProviderData(
            String txidValue, String qrCodeValue, String copyPasteValue) {
        this.txid = txidValue;
        this.qrCode = qrCodeValue;
        this.copyPaste = copyPasteValue;
    }

    /**
     * Transitions the charge from {@code PENDING} to {@code PAID} and records the payment instant.
     *
     * <p>The {@code paidAtValue} is stored as given; it is not checked for {@code null} or for
     * being in the future.
     *
     * @param paidAtValue the instant reported by the provider
     * @throws com.miqu3iasg.banking.pix.exception.InvalidPixStateTransitionException if the charge
     *     is not {@code PENDING}
     */
    public void markAsPaid(Instant paidAtValue) {
        requireCanTransitionTo(PixChargeStatus.PAID);
        this.status = PixChargeStatus.PAID;
        this.paidAt = paidAtValue;
    }

    /**
     * Transitions the charge from {@code PENDING} to {@code CANCELLED}.
     *
     * <p>The provider-side cancellation is performed by {@code PixService#cancelCharge} before this
     * method is called; the entity only records the new state.
     *
     * @throws com.miqu3iasg.banking.pix.exception.InvalidPixStateTransitionException if the charge
     *     is not {@code PENDING}
     */
    public void cancel() {
        requireCanTransitionTo(PixChargeStatus.CANCELLED);
        this.status = PixChargeStatus.CANCELLED;
    }

    /**
     * Transitions the charge from {@code PENDING} to {@code EXPIRED}.
     *
     * <p>Called by the expiration scheduler; the payment instant is left untouched.
     *
     * @throws com.miqu3iasg.banking.pix.exception.InvalidPixStateTransitionException if the charge
     *     is not {@code PENDING}
     */
    public void expire() {
        requireCanTransitionTo(PixChargeStatus.EXPIRED);
        this.status = PixChargeStatus.EXPIRED;
    }

    /**
     * Reports whether the charge is still pending past its expiry instant.
     *
     * <p>Based on the current system clock and evaluated on every call; it does not read or change
     * the persisted status. A paid, cancelled or expired charge always returns {@code false}.
     *
     * @return {@code true} if the status is {@code PENDING} and the expiry instant has passed
     */
    public boolean isExpired() {
        return status == PixChargeStatus.PENDING && Instant.now().isAfter(expiresAt);
    }

    /**
     * Reports whether the charge is in the terminal {@code CANCELLED} state.
     *
     * @return {@code true} if the status is {@code CANCELLED}
     */
    public boolean isCancelled() {
        return status == PixChargeStatus.CANCELLED;
    }

    /**
     * Applies the transition matrix of {@link PixChargeStatus} and raises the domain exception when
     * the target is not reachable from the current status.
     *
     * @param target the desired status
     * @throws InvalidPixStateTransitionException if the current status cannot transition to {@code
     *     target}
     */
    private void requireCanTransitionTo(PixChargeStatus target) {
        if (!this.status.canTransitionTo(target)) {
            throw new InvalidPixStateTransitionException(txid, this.status, target);
        }
    }
}
