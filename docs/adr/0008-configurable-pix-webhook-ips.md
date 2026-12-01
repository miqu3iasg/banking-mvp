# ADR-0008 Configurable PIX webhook IPs + trusted proxy

## Context

`PixWebhookController` compared `X-Forwarded-For` against the hardcoded constant `EFI_WEBHOOK_IP = "34.193.116.226"`. If Efí Bank changed its webhook delivery IP, all PIX webhook notifications were rejected with 403. Additionally, there was no webhook signature validation — only IP allowlisting, vulnerable to IP spoofing if `X-Forwarded-For` is trusted without a trusted-proxy check.

## Decision

Replace the hardcoded `EFI_WEBHOOK_IP` with the `WEBHOOK_EFI_IPS` environment variable (comma-separated list). Validate `X-Forwarded-For` only when `remoteAddr` is in a configured trusted-proxy list (`auth.security.trusted-proxy-ips`). Webhook signature/certificate validation is enforced at the infrastructure layer (ALB/Nginx per Efí Bank documentation); the application logs a warning if no signature header is present.

Implementation evidence (observed in code):
- `src/main/java/com/miqu3iasg/banking/shared/config/WebhookIpAllowlist.java`
- `src/main/java/com/miqu3iasg/banking/shared/config/WebhookClientIpResolver.java`

## Alternatives Considered

### Hardcoded IP (previous behavior)

Keep `EFI_WEBHOOK_IP = "34.193.116.226"` hardcoded. Rejected because Efí Bank IP changes break webhooks and require a code change + deploy.

### Application-level signature validation

Validate webhook signatures in the application. Rejected because signature validation is better handled at the infrastructure layer (ALB/Nginx) per Efí Bank documentation; the application logs a warning if no signature header is present.

## Consequences

### Positive

- Resilient to Efí Bank IP delivery changes
- Prevents `X-Forwarded-For` spoofing via trusted-proxy check
- Configuration-driven: no code change needed when IPs change

### Negative

- Webhook signature validation deferred to infrastructure layer; application only logs a warning if no signature is present
- Requires infrastructure team to configure ALB/Nginx for webhook signature validation

## References

- `README.md` (Design decisions, Configurable PIX webhook IPs + trusted proxy)
- `src/main/java/com/miqu3iasg/banking/shared/config/WebhookIpAllowlist.java`
