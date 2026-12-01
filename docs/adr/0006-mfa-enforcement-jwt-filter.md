# ADR-0006 MFA enforcement in JWT filter

## Context

The `JwtAuthenticationFilter` validates JWTs but never checks the `requiresMfa` flag returned by `AuthenticationService`. Users with MFA enabled could access protected endpoints using only their password or leaked credentials, without completing the TOTP challenge. This made MFA purely decorative and exposed financial accounts to unauthorized access.

## Decision

After JWT validation in `JwtAuthenticationFilter`, if the user has `requiresMfa=true` and no completed MFA challenge marker exists in the security context, return HTTP 403 before establishing authentication. A new `MfaChallengeService` records a completed TOTP challenge (validated via `MfaService`) as a short-lived Redis-backed marker scoped to the user. Public routes (login, register, password reset) remain unaffected.

Implementation evidence (observed in code):
- `src/main/java/com/miqu3iasg/banking/auth/security/JwtAuthenticationFilter.java`
- `src/main/java/com/miqu3iasg/banking/auth/service/MfaChallengeService.java`
- `src/main/java/com/miqu3iasg/banking/auth/service/MfaService.java`

## Alternatives Considered

### MFA check in each controller

Check `requiresMfa` in every protected controller method. Rejected because it scatters enforcement across controllers and is easy to forget.

### MFA enforced only at login

Require MFA only during authentication, not on subsequent requests. Rejected because a leaked session token would bypass MFA entirely.

## Consequences

### Positive

- MFA enforced for all protected endpoints, closing the MFA-bypass gap
- Centralized enforcement in a single filter
- Public authentication routes remain accessible without MFA

### Negative

- Adds a filter-level check maintained alongside security configuration
- Users with MFA enabled but no TOTP device are blocked until grace period or admin bypass

## References

- `README.md` (Design decisions, MFA enforcement in JWT filter)
