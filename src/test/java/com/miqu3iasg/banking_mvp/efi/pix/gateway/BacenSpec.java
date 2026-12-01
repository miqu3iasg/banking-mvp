package com.miqu3iasg.banking_mvp.efi.pix.gateway;

/** Constants derived from the BACEN Pix specification. */
public final class BacenSpec {
    /** The Txid Length. */
    public static final int TXID_LENGTH = 26;

    /** The Emv Qr Code Prefix. */
    public static final String EMV_QR_CODE_PREFIX = "00020101";

    /** The Efi Location Domain Prod. */
    public static final String EFI_LOCATION_DOMAIN_PROD = "pix.sejaefi.com.br";

    /** The Efi Location Domain Sandbox. */
    public static final String EFI_LOCATION_DOMAIN_SANDBOX = "qrcodespix-h.sejaefi.com.br";

    private BacenSpec() {}
}
