# ADR-0007 JWT blacklist fail-closed

## Context

`TokenBlacklistService.isBlacklisted()` returned `false` when Redis was unavailable, allowing revoked tokens (logout, password change, fraud) to remain valid during Redis outages. This made token revocation unreliable and exposed the system to unauthorized access after a token should have been revoked.

## Decision

`TokenBlacklistService.isBlacklisted()` returns `true` (rejects) when Redis is unavailable, configured by `auth.redis.fail-open=false` in production. A critical log is emitted when Redis is down. The `blacklistToken` write also logs a warning when Redis is unavailable.

Implementation evidence (observed in code):
- `src/main/java/com/miqu3iasg/banking/auth/service/LockoutService.java` (and related blacklist logic)
- `application-prod.properties`: `auth.redis.fail-open=false`

## Alternatives Considered

### Fail-open (return false when Redis down)

Treat Redis unavailability as "not blacklisted". Rejected because revoked tokens remain valid during outages, undermining revocation (logout, password change, fraud).

### Fail-closed with retry

Retry Redis before rejecting. Rejected because retries add latency and do not change the availability/security trade-off; fail-closed is simpler and safer.

## Consequences

### Positive

- Revoked tokens are always rejected, even during Redis outages
- Security takes precedence over availability for revoked tokens
- Critical log alerts operators to Redis outages affecting security

### Negative

- During a Redis outage, ALL users are blocked from authentication, including legitimate users with valid non-revoked tokens
- Requires Redis monitoring and failover to minimize availability impact

## References

- `README.md` (Design decisions, JWT blacklist fail-closed)
- `src/main/resources/application-prod.properties`
