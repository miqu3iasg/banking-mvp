package com.miqu3iasg.banking.shared.observability;

/** Constant attribute keys used for distributed tracing of external operations. */
public final class TracingAttributes {

    /** PIX transaction identifier attribute key. */
    public static final String TXID = "banking.txid";

    /** CNPJ document attribute key. */
    public static final String CNPJ = "banking.cnpj";

    /** PIX key attribute key. */
    public static final String PIX_KEY = "banking.pix.key";

    /** Operation name attribute key. */
    public static final String OPERATION = "banking.operation";

    /** Charge identifier attribute key. */
    public static final String CHARGE_ID = "banking.charge.id";

    private TracingAttributes() {}
}
