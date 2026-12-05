package com.miqu3iasg.banking.account.exception;

import com.miqu3iasg.banking.shared.exception.FaultCode;

/**
 * Fault codes for the Account bounded context.
 *
 * <p>Code range: {@code BANKING_ACC_001} – {@code BANKING_ACC_099}. Each constant fixes the HTTP
 * status returned by {@code GlobalExceptionHandler}, so the status is a property of the code, not
 * of the call site.
 *
 * <p>Not every constant has a producer: {@code ACCOUNT_HOLDER_NOT_FOUND}, {@code ACCOUNT_INACTIVE},
 * {@code ACCOUNT_FROZEN} and {@code BALANCE_BELOW_MINIMUM} are reserved for behaviour that does not
 * exist yet.
 *
 * <p>Usage:
 *
 * <pre>{@code
 * throw BusinessException.of(AccountFaultCode.ACCOUNT_NOT_FOUND,
 *     Map.of("accountId", id));
 * }</pre>
 */
public enum AccountFaultCode implements FaultCode {
    /**
     * The account does not exist, or is not owned by the caller; thrown by {@code
     * AccountNotFoundException}.
     */
    ACCOUNT_NOT_FOUND("BANKING_ACC_001", "Account not found", 404),
    /** Holder lookup failure; no code path produces it yet. */
    ACCOUNT_HOLDER_NOT_FOUND("BANKING_ACC_002", "Account holder not found", 404),

    /** The document already has an account; also used for any insert integrity violation. */
    ACCOUNT_ALREADY_EXISTS("BANKING_ACC_010", "Account already exists for this customer", 409),

    /** Reserved: no producer yet; the status model has no INACTIVE state. */
    ACCOUNT_INACTIVE("BANKING_ACC_020", "Account is inactive", 422),
    /**
     * The account is not {@code ACTIVE}; thrown by {@code AccountBlockedException}, including for
     * {@code CLOSED} accounts.
     */
    ACCOUNT_BLOCKED("BANKING_ACC_021", "Account is blocked due to suspicious activity", 403),
    /** An unblock was attempted on an account whose status is not {@code BLOCKED}. */
    ACCOUNT_NOT_BLOCKED("BANKING_ACC_022", "Account is not blocked", 422),
    /** Reserved: no producer yet; there is no court-order freeze feature. */
    ACCOUNT_FROZEN("BANKING_ACC_023", "Account is frozen by court order", 403),
    /**
     * A block was attempted on a {@code CLOSED} account; thrown by {@code AccountClosedException}.
     */
    ACCOUNT_CLOSED("BANKING_ACC_024", "Account has been permanently closed", 422),

    /**
     * A debit or transfer exceeds the available balance; thrown by {@code
     * InsufficientFundsException}.
     */
    INSUFFICIENT_FUNDS("BANKING_ACC_030", "Insufficient funds to complete the operation", 422),
    /**
     * A close was attempted while the balance is positive; thrown by {@code
     * Account.requireZeroBalance}.
     */
    ACCOUNT_HAS_POSITIVE_BALANCE(
            "BANKING_ACC_031", "Account has a positive balance and cannot be closed", 422),
    /** Reserved: no producer yet; accounts have no minimum balance. */
    BALANCE_BELOW_MINIMUM("BANKING_ACC_032", "Balance would fall below required minimum", 422);

    /** Wire identifier, for example {@code BANKING_ACC_001}. */
    private final String code;

    /** Message used when no more specific message is supplied. */
    private final String defaultMessage;

    /** HTTP status mapped by {@code GlobalExceptionHandler}. */
    private final int httpStatus;

    /**
     * Constructs a fault code.
     *
     * @param codeValue the wire identifier
     * @param defaultMessageValue the default human-readable message
     * @param httpStatusValue the HTTP status returned for this code
     */
    AccountFaultCode(String codeValue, String defaultMessageValue, int httpStatusValue) {
        this.code = codeValue;
        this.defaultMessage = defaultMessageValue;
        this.httpStatus = httpStatusValue;
    }

    @Override
    public String getCode() {
        return code;
    }

    @Override
    public String getDefaultMessage() {
        return defaultMessage;
    }

    @Override
    public int getHttpStatus() {
        return httpStatus;
    }

    /**
     * Renders {@code NAME(code)}, the form used in logs.
     *
     * @return the enum name and wire code
     */
    @Override
    public String toString() {
        return String.format("%s(%s)", name(), code);
    }
}
