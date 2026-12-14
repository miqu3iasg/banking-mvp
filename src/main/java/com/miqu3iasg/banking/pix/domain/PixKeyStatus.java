package com.miqu3iasg.banking.pix.domain;

/**
 * Lifecycle status of a PIX key.
 *
 * <p>Deletion is soft: a {@code DELETED} row is retained for audit and no longer counts for key
 * uniqueness, so its value can be registered again.
 */
public enum PixKeyStatus {
    /** Key usable to receive payments. */
    ACTIVE,
    /** Key soft-deleted; retained for audit but no longer usable. */
    DELETED
}
