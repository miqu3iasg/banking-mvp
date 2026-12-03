package com.miqu3iasg.banking.auth.domain;

/** Enum Permission. */
public enum Permission {
    /** The USER_READ. */
    USER_READ,
    /** The USER_WRITE. */
    USER_WRITE,
    /** The USER_DELETE. */
    USER_DELETE,
    /** The USER_IMPERSONATE. */
    USER_IMPERSONATE,
    /** The ACCOUNT_READ. */
    ACCOUNT_READ,
    /** The ACCOUNT_WRITE. */
    ACCOUNT_WRITE,
    /** The TRANSACTION_READ. */
    TRANSACTION_READ,
    /** The TRANSACTION_WRITE. */
    TRANSACTION_WRITE,
    /** The AUDIT_READ. */
    AUDIT_READ,
    /** The ADMIN_MANAGE. */
    ADMIN_MANAGE,
    /** The SERVICE_INVOKE. */
    SERVICE_INVOKE
}
