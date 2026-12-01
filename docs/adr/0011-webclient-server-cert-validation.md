# ADR-0011 WebClient server certificate validation (mTLS trust manager)

## Context

`EfiWebClientConfig.buildMtlsHttpClient()` configured only `keyManager` (client certificate) for mTLS to Efí Bank. It did not configure `trustManager`, so the Efí Bank server certificate was not explicitly validated. This was vulnerable to man-in-the-middle attacks in corporate proxy/SSL inspection networks.

## Decision

Configure `trustManager` in `SslContextBuilder` using the Efí Bank server certificate chain. Client certificate (PKCS#12) remains via `keyManager`.

Implementation evidence (observed in code):
- `src/main/java/com/miqu3iasg/banking/shared/config/EfiWebClientConfig.java`
- `src/main/java/com/miqu3iasg/banking/shared/config/WebhookMtlsConfig.java`

## Alternatives Considered

### Client-certificate-only mTLS (previous behavior)

Configure only `keyManager`, trusting any server certificate presented. Rejected because it is vulnerable to MITM in inspected networks.

### Disable server validation entirely

Skip trust manager and accept any server certificate. Rejected because it defeats the purpose of mutual TLS.

## Consequences

### Positive

- Mutual TLS validates both client and server
- Protects against MITM in inspected/proxy networks

### Negative

- Requires managing the Efí Bank server certificate truststore
- Certificate rotation requires truststore update

## References

- `README.md` (Design decisions, WebClient server certificate validation)
- `src/main/java/com/miqu3iasg/banking/shared/config/EfiWebClientConfig.java`
