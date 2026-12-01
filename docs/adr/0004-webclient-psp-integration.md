# ADR-0004 WebClient for PSP integration

## Context

The application is synchronous (Spring MVC), but calls to Efí Bank (PIX and boleto) are I/O-bound and benefit from a modern HTTP client with connection pooling and fine-grained timeouts.

## Decision

Use `WebClient` instead of `RestTemplate` for PSP integration, with explicit `.block()` calls at the MVC boundary to bridge the synchronous controller layer and the reactive client.

Implementation evidence (observed in code):
- `src/main/java/com/miqu3iasg/banking/pix/gateway/EfiPixGateway.java`
- `src/main/java/com/miqu3iasg/banking/pix/gateway/EfiPixAuthGateway.java`
- `src/main/java/com/miqu3iasg/banking/pix/gateway/EfiEvpGateway.java`
- `src/main/java/com/miqu3iasg/banking/boleto/gateway/EfiBoletoGateway.java`
- `src/main/java/com/miqu3iasg/banking/boleto/gateway/EfiBoletoAuthGateway.java`
- `src/main/java/com/miqu3iasg/banking/shared/config/EfiWebClientConfig.java`

## Alternatives Considered

### RestTemplate

Spring's synchronous HTTP client. Rejected because it is in maintenance mode, has weaker connection/timeout control, and lacks native mTLS configuration via `SslContextBuilder`.

### Fully reactive stack (WebFlux controllers)

Rewrite controllers as reactive. Rejected because the application is fundamentally synchronous (JPA, blocking DB calls); a partial reactive migration would add complexity without benefit.

## Consequences

### Positive

- Better connection management and timeout API (`Duration.ofSeconds(10)`)
- Native mTLS support via PKCS#12 (`SslContextBuilder` with `keyManager` and `trustManager`)
- Open path to a reactive evolution if needed

### Negative

- `.block()` is a bridge between models, not a reactive architecture
- At scale, requires adequate thread pool sizing for the blocking calls

## References

- `docs/overview/technical-description.md` (section 3, Modules)
- `README.md` (Design decisions, WebClient for PSP integration)
- `src/main/java/com/miqu3iasg/banking/shared/config/EfiWebClientConfig.java`
