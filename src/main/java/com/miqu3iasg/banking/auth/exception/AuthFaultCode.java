package com.miqu3iasg.banking.auth.exception;

import com.miqu3iasg.banking.shared.exception.FaultCode;
import org.springframework.http.HttpStatus;

/**
 * Fault codes for the Auth bounded context.
 *
 * <p>Code range: {@code BANKING_AUTH_001} – {@code BANKING_AUTH_099}
 */
public enum AuthFaultCode implements FaultCode {
    /** The INVALID_CREDENTIALS. */
    INVALID_CREDENTIALS("BANKING_AUTH_001", "Invalid credentials", HttpStatus.UNAUTHORIZED.value()),
    /** The USER_NOT_FOUND. */
    USER_NOT_FOUND("BANKING_AUTH_002", "User not found", HttpStatus.NOT_FOUND.value()),
    /** The USER_ALREADY_EXISTS. */
    USER_ALREADY_EXISTS("BANKING_AUTH_003", "User already exists", HttpStatus.CONFLICT.value()),
    /** The WEAK_PASSWORD. */
    WEAK_PASSWORD(
            "BANKING_AUTH_004",
            "Password does not meet complexity requirements",
            HttpStatus.BAD_REQUEST.value()),
    /** The MFA_SETUP_FAILED. */
    MFA_SETUP_FAILED("BANKING_AUTH_005", "MFA setup failed", HttpStatus.BAD_REQUEST.value()),
    /** The TOKEN_EXPIRED. */
    TOKEN_EXPIRED("BANKING_AUTH_006", "Token has expired", HttpStatus.UNAUTHORIZED.value()),
    /** The TOKEN_INVALID. */
    TOKEN_INVALID("BANKING_AUTH_007", "Token is invalid", HttpStatus.UNAUTHORIZED.value()),
    /** The TOKEN_REVOKED. */
    TOKEN_REVOKED("BANKING_AUTH_008", "Token has been revoked", HttpStatus.UNAUTHORIZED.value()),
    /** The MFA_REQUIRED. */
    MFA_REQUIRED("BANKING_AUTH_009", "MFA is required", HttpStatus.FORBIDDEN.value()),
    /** The MFA_INVALID. */
    MFA_INVALID("BANKING_AUTH_010", "Invalid MFA code", HttpStatus.BAD_REQUEST.value()),
    /** The MFA_VERIFICATION_FAILED. */
    MFA_VERIFICATION_FAILED(
            "BANKING_AUTH_011", "MFA verification failed", HttpStatus.BAD_REQUEST.value()),
    /** The ACCOUNT_LOCKED. */
    ACCOUNT_LOCKED("BANKING_AUTH_012", "Account is locked", HttpStatus.FORBIDDEN.value()),
    /** The API_KEY_INVALID. */
    API_KEY_INVALID("BANKING_AUTH_013", "Invalid API key", HttpStatus.UNAUTHORIZED.value()),
    /** The API_KEY_NOT_FOUND. */
    API_KEY_NOT_FOUND("BANKING_AUTH_014", "API key not found", HttpStatus.NOT_FOUND.value()),
    /** The INSUFFICIENT_ROLE. */
    INSUFFICIENT_ROLE(
            "BANKING_AUTH_015",
            "Insufficient role for this operation",
            HttpStatus.FORBIDDEN.value()),
    /** The PWD_001. */
    PWD_001("BANKING_AUTH_016", "Password validation failed", HttpStatus.BAD_REQUEST.value()),
    /** The PWD_002. */
    PWD_002(
            "BANKING_AUTH_017",
            "Password does not meet complexity requirements",
            HttpStatus.BAD_REQUEST.value()),
    /** The AUTH_007. */
    AUTH_007("BANKING_AUTH_018", "Token validation failed", HttpStatus.UNAUTHORIZED.value()),
    /** The AUTH_010. */
    AUTH_010("BANKING_AUTH_019", "Token is invalid or expired", HttpStatus.UNAUTHORIZED.value()),
    /** The REG_002. */
    REG_002("BANKING_AUTH_020", "Registration failed", HttpStatus.BAD_REQUEST.value()),
    /** The REG_004. */
    REG_004("BANKING_AUTH_021", "Email already registered", HttpStatus.CONFLICT.value()),
    /** The REG_005. */
    REG_005("BANKING_AUTH_022", "Invalid registration data", HttpStatus.BAD_REQUEST.value()),
    /** The PWD_003. */
    PWD_003("BANKING_AUTH_023", "Password too short", HttpStatus.BAD_REQUEST.value()),
    /** The PWD_005. */
    PWD_005(
            "BANKING_AUTH_025",
            "Password must contain at least one digit",
            HttpStatus.BAD_REQUEST.value()),
    /** The PWD_006. */
    PWD_006(
            "BANKING_AUTH_024",
            "Password must contain uppercase and lowercase letters",
            HttpStatus.BAD_REQUEST.value()),
    /** The API_002. */
    API_002("BANKING_AUTH_026", "API key expired", HttpStatus.UNAUTHORIZED.value()),
    /** The API_003. */
    API_003("BANKING_AUTH_027", "API key revoked", HttpStatus.UNAUTHORIZED.value()),
    /** The API_004. */
    API_004("BANKING_AUTH_028", "API key IP not allowed", HttpStatus.FORBIDDEN.value()),
    /** The RATE_002. */
    RATE_002("BANKING_AUTH_029", "Rate limit exceeded", HttpStatus.TOO_MANY_REQUESTS.value()),
    /** The REG_001. */
    REG_001("BANKING_AUTH_030", "User already registered", HttpStatus.CONFLICT.value()),
    /** The AUTH_002. */
    AUTH_002("BANKING_AUTH_031", "User not found or inactive", HttpStatus.UNAUTHORIZED.value()),
    /** The AUTH_003. */
    AUTH_003("BANKING_AUTH_032", "Account is locked", HttpStatus.FORBIDDEN.value()),
    /** The AUTH_004. */
    AUTH_004("BANKING_AUTH_033", "Account is suspended", HttpStatus.FORBIDDEN.value());

    /** The Code. */
    private final String code;

    /** The Default Message. */
    private final String defaultMessage;

    /** The Status. */
    private final int httpStatus;

    AuthFaultCode(String codeValue, String defaultMessageValue, int httpStatusValue) {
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

    @Override
    public String toString() {
        return String.format("%s(%s)", name(), code);
    }
}
