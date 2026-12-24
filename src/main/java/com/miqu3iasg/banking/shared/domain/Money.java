package com.miqu3iasg.banking.shared.domain;

import com.miqu3iasg.banking.account.domain.AccountType;
import com.miqu3iasg.banking.shared.exception.CurrencyMismatchException;
import com.miqu3iasg.banking.shared.exception.InvalidCurrencyException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/**
 * Immutable monetary value object that encapsulates an amount and its currency.
 *
 * <p>All amounts are normalised to a fixed scale ({@link #SCALE}) with {@link #ROUNDING} in the
 * canonical constructor, so values that differ only in {@link BigDecimal#scale()} compare and hash
 * identically. Negative amounts are rejected, and {@link #subtract} refuses to produce one.
 *
 * <p>Arithmetic requires both operands to share the same currency; a mismatch fails with {@link
 * CurrencyMismatchException} instead of converting.
 *
 * <p>This class is a {@code record} and is therefore immutable and thread-safe.
 *
 * @param amount the monetary amount, never {@code null}
 * @param currency the ISO 4217 currency, never {@code null}
 */
public record Money(BigDecimal amount, Currency currency) {

    /** Brazilian Real ({@code BRL}), the platform's default currency. */
    public static final Currency BRL = Currency.getInstance("BRL");

    /**
     * Rounding mode applied when normalising an amount to {@link #SCALE}; half-even avoids the
     * upward bias of {@code HALF_UP} on exact ties.
     */
    public static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;

    /**
     * Number of decimal places every amount is normalised to. Four is finer than a cent, so
     * fractional inputs retain sub-cent precision.
     */
    public static final int SCALE = 4;

    /**
     * Validates and normalizes the components of this record.
     *
     * <p>Rejects {@code null} amount or currency, and negative amounts. The amount is rounded to
     * {@link #SCALE} decimal places using {@link #ROUNDING}.
     *
     * @param amount the monetary amount, never {@code null}
     * @param currency the ISO 4217 currency, never {@code null}
     * @throws IllegalArgumentException if amount is negative
     * @throws NullPointerException if amount or currency is {@code null}
     */
    public Money {
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(currency, "currency must not be null");

        if (amount.signum() < 0) {
            throw new IllegalArgumentException(
                    "Money amount must not be negative, got: " + amount.toPlainString());
        }

        amount = amount.setScale(SCALE, ROUNDING);
    }

    /**
     * Creates a {@link Money} from a decimal amount and a currency code string.
     *
     * @param amount the monetary amount, never {@code null}
     * @param currencyCode the ISO 4217 currency code (e.g. {@code "BRL"})
     * @return a new {@link Money} instance
     * @throws InvalidCurrencyException if the currency code is not recognized
     */
    public static Money of(BigDecimal amount, String currencyCode) {
        return new Money(amount, parseCurrency(currencyCode));
    }

    /**
     * Creates a {@link Money} in Brazilian Reals from a decimal amount.
     *
     * @param amount the monetary amount, never {@code null}
     * @return a new {@link Money} denominated in BRL
     */
    public static Money of(BigDecimal amount) {
        return new Money(amount, BRL);
    }

    /**
     * Creates a {@link Money} from a decimal amount and a {@link Currency}.
     *
     * @param amount the monetary amount, never {@code null}
     * @param currency the ISO 4217 currency, never {@code null}
     * @return a new {@link Money} instance
     */
    public static Money of(BigDecimal amount, Currency currency) {
        return new Money(amount, currency);
    }

    /**
     * Creates a {@link Money} from a string amount and a currency code string.
     *
     * @param amount the monetary amount as a string, never {@code null}
     * @param currencyCode the ISO 4217 currency code (e.g. {@code "BRL"})
     * @return a new {@link Money} instance
     * @throws NumberFormatException if the amount string cannot be parsed
     * @throws InvalidCurrencyException if the currency code is not recognized
     */
    public static Money of(String amount, String currencyCode) {
        return of(new BigDecimal(amount), currencyCode);
    }

    /**
     * Creates a zero {@link Money} value for the given currency code.
     *
     * @param currencyCode the ISO 4217 currency code (e.g. {@code "BRL"})
     * @return a zero {@link Money} instance
     * @throws InvalidCurrencyException if the currency code is not recognized
     */
    public static Money zero(String currencyCode) {
        return of(BigDecimal.ZERO, currencyCode);
    }

    /**
     * Creates a zero {@link Money} value for the given {@link Currency}.
     *
     * @param currency the ISO 4217 currency, never {@code null}
     * @return a zero {@link Money} instance
     */
    public static Money zero(Currency currency) {
        return of(BigDecimal.ZERO, currency);
    }

    /**
     * Creates a {@link Money} in Brazilian Reals from a decimal amount.
     *
     * @param amount the monetary amount, never {@code null}
     * @return a new {@link Money} denominated in BRL
     */
    public static Money brl(BigDecimal amount) {
        return new Money(amount, BRL);
    }

    /**
     * Creates a {@link Money} in Brazilian Reals from a string amount.
     *
     * @param amount the monetary amount as a string, never {@code null}
     * @return a new {@link Money} denominated in BRL
     * @throws NumberFormatException if the amount string cannot be parsed
     */
    public static Money brl(String amount) {
        return brl(new BigDecimal(amount));
    }

    /**
     * Adds another {@link Money} amount to this one.
     *
     * <p>Both amounts must have the same currency.
     *
     * @param other the amount to add, never {@code null}
     * @return a new {@link Money} representing the sum
     * @throws CurrencyMismatchException if the currencies differ
     * @throws NullPointerException if other is {@code null}
     */
    public Money add(Money other) {
        requireSameCurrency(other);
        return new Money(this.amount.add(other.amount), this.currency);
    }

    /**
     * Subtracts another {@link Money} amount from this one.
     *
     * <p>Both amounts must have the same currency. The result cannot be negative.
     *
     * @param other the amount to subtract, never {@code null}
     * @return a new {@link Money} representing the difference
     * @throws CurrencyMismatchException if the currencies differ
     * @throws IllegalArgumentException if the result would be negative
     * @throws NullPointerException if other is {@code null}
     */
    public Money subtract(Money other) {
        requireSameCurrency(other);
        BigDecimal result = this.amount.subtract(other.amount);

        if (result.signum() < 0) {
            throw new IllegalArgumentException(
                    "Subtraction would produce a negative amount: %s - %s"
                            .formatted(this.amount.toPlainString(), other.amount.toPlainString()));
        }

        return new Money(result, this.currency);
    }

    /**
     * Compares this amount to another.
     *
     * <p>Both amounts must have the same currency.
     *
     * @param other the amount to compare against, never {@code null}
     * @return {@code true} if this amount is strictly greater than other
     * @throws CurrencyMismatchException if the currencies differ
     * @throws NullPointerException if other is {@code null}
     */
    public boolean isGreaterThan(Money other) {
        requireSameCurrency(other);
        return this.amount.compareTo(other.amount) > 0;
    }

    /**
     * Compares this amount to another.
     *
     * <p>Both amounts must have the same currency.
     *
     * @param other the amount to compare against, never {@code null}
     * @return {@code true} if this amount is strictly less than other
     * @throws CurrencyMismatchException if the currencies differ
     * @throws NullPointerException if other is {@code null}
     */
    public boolean isLessThan(Money other) {
        requireSameCurrency(other);
        return this.amount.compareTo(other.amount) < 0;
    }

    /**
     * Compares this amount to another.
     *
     * <p>Both amounts must have the same currency.
     *
     * @param other the amount to compare against, never {@code null}
     * @return {@code true} if this amount is greater than or equal to other
     * @throws CurrencyMismatchException if the currencies differ
     * @throws NullPointerException if other is {@code null}
     */
    public boolean isGreaterThanOrEqualTo(Money other) {
        requireSameCurrency(other);
        return this.amount.compareTo(other.amount) >= 0;
    }

    /**
     * Checks whether this amount is zero.
     *
     * @return {@code true} if the amount equals zero
     */
    public boolean isZero() {
        return this.amount.signum() == 0;
    }

    /**
     * Checks whether this amount is positive.
     *
     * @return {@code true} if the amount is strictly greater than zero
     */
    public boolean isPositive() {
        return this.amount.signum() > 0;
    }

    /**
     * Checks whether this amount is negative.
     *
     * <p>Always {@code false} for a value built through this record: the canonical constructor
     * rejects negative amounts, so the predicate exists for symmetry with {@link #isPositive()} and
     * to guard any future construction path that bypasses normalisation.
     *
     * @return {@code true} if the amount is strictly less than zero
     */
    public boolean isNegative() {
        return this.amount.signum() < 0;
    }

    /**
     * Returns the default currency for a given account type.
     *
     * <p>Every account type currently maps to {@link #BRL}. This method is the only reason the
     * {@code shared} module depends on {@code account.domain.AccountType}; the coupling is kept to
     * this single switch.
     *
     * @param accountType the account type, never {@code null}
     * @return the default {@link Currency} for the account type
     * @throws NullPointerException if accountType is {@code null}
     */
    public static Currency defaultCurrencyForAccountType(AccountType accountType) {
        return switch (accountType) {
            case CHECKING, SAVINGS -> BRL;
        };
    }

    /**
     * Parses an ISO 4217 currency code into a {@link Currency} instance.
     *
     * @param currencyCode the ISO 4217 currency code (e.g. {@code "USD"}, {@code "BRL"})
     * @return the corresponding {@link Currency}
     * @throws InvalidCurrencyException if the currency code is not recognized
     */
    public static Currency parseCurrency(String currencyCode) {
        try {
            return Currency.getInstance(currencyCode);
        } catch (IllegalArgumentException e) {
            throw new InvalidCurrencyException(currencyCode, e);
        }
    }

    /**
     * Ensures two monetary amounts share the same currency.
     *
     * @param other the other amount to compare, never {@code null}
     * @throws CurrencyMismatchException if the currencies differ
     * @throws NullPointerException if other is {@code null}
     */
    private void requireSameCurrency(Money other) {
        Objects.requireNonNull(other, "other must not be null");
        if (!this.currency.equals(other.currency)) {
            throw new CurrencyMismatchException(this.currency, other.currency);
        }
    }
}
