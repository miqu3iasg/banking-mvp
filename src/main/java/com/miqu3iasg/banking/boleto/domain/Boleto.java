package com.miqu3iasg.banking.boleto.domain;

import com.miqu3iasg.banking.boleto.exception.InvalidBoletoStateTransitionException;
import com.miqu3iasg.banking.shared.domain.AuditableEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Entity representing a boleto in the {@code boletos} table.
 *
 * <p>A boleto is a Brazilian payment slip with a barcode, due date, and payer information. The
 * lifecycle transitions from PENDING to PAID or EXPIRED.
 *
 * <p>Extends {@link AuditableEntity} for audit columns.
 */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "boletos",
        indexes = {
            @Index(name = "idx_boletos_account_date", columnList = "account_id, created_at"),
            @Index(
                    name = "idx_boletos_provider_charge_id",
                    columnList = "provider_charge_id",
                    unique = true)
        })
/** Class Boleto. */
public class Boleto extends AuditableEntity {
    /** The Account. */
    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    /** The Payer Name. */
    @Column(name = "payer_name", nullable = false, length = 200)
    private String payerName;

    /**
     * The Embedded.
     *
     * @param name the name.
     * @param false the false.
     * @param length the length.
     * @return the result.
     */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(
                name = "street",
                column = @Column(name = "payer_street", nullable = false, length = 200)),
        @AttributeOverride(
                name = "number",
                column = @Column(name = "payer_number", nullable = false, length = 20)),
        @AttributeOverride(
                name = "neighborhood",
                column = @Column(name = "payer_neighborhood", nullable = false, length = 100)),
        @AttributeOverride(
                name = "zipcode",
                column = @Column(name = "payer_zipcode", nullable = false, length = 8)),
        @AttributeOverride(
                name = "city",
                column = @Column(name = "payer_city", nullable = false, length = 100)),
        @AttributeOverride(
                name = "state",
                column = @Column(name = "payer_state", nullable = false, length = 2))
    })
    /** The Payer Address. */
    private Address payerAddress;

    /** The Payer Document. */
    @Column(name = "payer_document", nullable = false, length = 14)
    private String payerDocument;

    /** The Amount. */
    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    /** The Due Date. */
    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    /** The Description. */
    @Column(nullable = false, length = 500)
    private String description;

    /**
     * Numeric charge ID returned by Efí Bank after issuance. Used to correlate with webhook
     * notifications.
     */
    @Column(name = "provider_charge_id")
    private Long providerChargeId;

    /**
     * The barcode (linha digitável) of the boleto. Example: "00000.00000 00000.000000 00000.000000
     * 0 00000000000000"
     *
     * @param view the view.
     * @return the result.
     */
    @Column(columnDefinition = "TEXT")
    private String barcode;

    /** Public link to the boleto (PDF/HTML view). */
    @Column(name = "billet_link", columnDefinition = "TEXT")
    private String billetLink;

    /** The Pdf. */
    @Column(name = "pdf_url", columnDefinition = "TEXT")
    private String pdfUrl;

    /** The Status. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BoletoStatus status;

    /** The Paid At. */
    @Column(name = "paid_at")
    private Instant paidAt;

    /**
     * Creates a new boleto in PENDING status.
     *
     * @param accountId the account identifier
     * @param payerName the payer name
     * @param payerDocument the payer document (CPF/CNPJ)
     * @param payerAddress the payer address, never {@code null}
     * @param amount the boleto amount, never {@code null}, must be positive
     * @param dueDate the due date, must be in the future
     * @param description the boleto description
     * @return a new {@link Boleto} instance
     */
    public static Boleto issue(
            UUID accountId,
            String payerName,
            String payerDocument,
            Address payerAddress,
            BigDecimal amount,
            LocalDate dueDate,
            String description) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Boleto amount must be positive, got: " + amount);
        }
        if (dueDate == null || !dueDate.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException(
                    "Boleto due date must be in the future, got: " + dueDate);
        }

        var boleto = new Boleto();
        boleto.accountId = accountId;
        boleto.payerName = payerName;
        boleto.payerDocument = payerDocument;
        boleto.payerAddress = payerAddress;
        boleto.amount = amount;
        boleto.dueDate = dueDate;
        boleto.description = description;
        boleto.status = BoletoStatus.PENDING;
        return boleto;
    }

    /**
     * Enriches this boleto with provider data after issuance.
     *
     * @param providerChargeIdValue the providerChargeIdValue.
     * @param barcodeValue the barcodeValue.
     * @param billetLinkValue the billetLinkValue.
     * @param pdfUrlValue the pdfUrlValue.
     */
    public void enrichWithProviderData(
            long providerChargeIdValue,
            String barcodeValue,
            String billetLinkValue,
            String pdfUrlValue) {
        this.providerChargeId = providerChargeIdValue;
        this.barcode = barcodeValue;
        this.billetLink = billetLinkValue;
        this.pdfUrl = pdfUrlValue;
    }

    /**
     * Marks this boleto as paid.
     *
     * <p>Only PENDING boletos can be marked as paid.
     *
     * @throws InvalidBoletoStateTransitionException if the current status does not allow
     *     transitioning to PAID
     * @param paidAtValue the paidAtValue.
     */
    public void markAsPaid(Instant paidAtValue) {
        requireCanTransitionTo(BoletoStatus.PAID);
        this.status = BoletoStatus.PAID;
        this.paidAt = paidAtValue;
    }

    /**
     * Marks this boleto as expired.
     *
     * <p>Only PENDING boletos can be expired.
     *
     * @throws InvalidBoletoStateTransitionException if the current status does not allow
     *     transitioning to EXPIRED
     */
    public void expire() {
        requireCanTransitionTo(BoletoStatus.EXPIRED);
        this.status = BoletoStatus.EXPIRED;
    }

    /**
     * Checks whether this boleto is expired (PENDING and past due date).
     *
     * @return {@code true} if expired
     */
    public boolean isExpired() {
        return status == BoletoStatus.PENDING && LocalDate.now().isAfter(dueDate);
    }

    /**
     * Checks whether this boleto is paid.
     *
     * @return {@code true} if paid
     */
    public boolean isPaid() {
        return status == BoletoStatus.PAID;
    }

    private void requireCanTransitionTo(BoletoStatus target) {
        if (!this.status.canTransitionTo(target)) {
            throw new InvalidBoletoStateTransitionException(
                    providerChargeId != null ? providerChargeId.toString() : "(unpersisted)",
                    this.status,
                    target);
        }
    }
}
