# ADR-0005 Caffeine instead of Redis for OAuth tokens

## Context

Efí Bank OAuth access tokens expire in ~3600s and are obtained via client credentials with mTLS. The application needed a low-latency token cache without adding another operational component.

## Decision

Cache the access token in Caffeine (in-process, per instance), with a TTL below the real expiration and manual eviction on 401 responses from the PSP.

Implementation evidence (observed in code):
- `src/main/java/com/miqu3iasg/banking/pix/gateway/EfiPixAuthGateway.java`
- `src/main/java/com/miqu3iasg/banking/boleto/gateway/EfiBoletoAuthGateway.java`
- Cache names configured: `efi-oauth-token`, `cnpj` (application-dev.properties)

## Alternatives Considered

### Redis-shared OAuth cache

Share OAuth tokens across instances via Redis. Rejected because each instance already obtains its own token via mTLS client credentials; Caffeine avoids an extra dependency and gives sub-millisecond access.

### No cache (fetch token on every PSP call)

Obtain a new OAuth token for every PSP call. Rejected because it adds latency and hits the OAuth endpoint excessively.

## Consequences

### Positive

- No additional operational component
- Token retrieval at sub-millisecond latency

### Negative

- Each instance maintains its own token (no cross-instance sharing)
- Reactive renewal on cache miss or 401 eviction

## References

- `README.md` (Design decisions, Caffeine instead of Redis for OAuth tokens)
- `src/main/java/com/miqu3iasg/banking/pix/gateway/EfiPixAuthGateway.java`
