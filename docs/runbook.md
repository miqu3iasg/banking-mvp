# Operational Runbook — banking-mvp

**Version:** 1.0  
**Branch:** `fix/production-readiness-review`  
**Application:** banking-mvp (modular monolith Java 21 + Spring Boot 4)  
**Scope:** Operational and incident response procedures for the production environment.  
**Storage:** versioned in `docs/runbook.md` (banking-mvp repository).  
**Review:** every quarter or after any severe incident (P1/P2).

---

## 1. Escalation Contacts

| Role | Contact | Channel |
|------|---------|---------|
| Operations lead | +55 XX XXXX-XXXX | Slack #ops-alerts |
| Backend on-call | +55 XX XXXX-XXXX | Slack #ops-alerts |
| Security / Infrastructure | security@empresa.exemplo | E-mail + Slack #sec-ops |
| DBA (PostgreSQL) | dba@empresa.exemplo | E-mail |
| Efí Bank (PSP support) | suporte.efi@efipay.com.br | Efí Portal / phone |

> Set real contacts before production deploy. This runbook is not in effect until contacts are validated.

---

## 2. Application Context

- Database: PostgreSQL 17 (single instance at initial deploy; HA on roadmap — I02)
- Cache/security state: Redis 7
- Observability: Prometheus + Grafana + Jaeger (OTLP)
- Payments: Efí Bank (PIX and boleto) via mTLS (WebClient)
- Authentication: JWT RS256, keys in `data/keys/` (interim) — migrate to KMS/Vault (I03)
- API keys, passwords and certificates: environment variables / secrets management (I03)

---

## 3. Procedures

### 3.1 PostgreSQL Failover (I02)

**Objective:** Restore writes/reads after primary database failure.

**Symptoms:** Database connection errors, transaction timeouts, `CannotAcquireConnectionException`.

**Procedure:**
1. Confirm the failure: `pg_isready -h <primary> -U <user>`.
2. If the primary is down and a standby is configured (HA/managed), trigger failover at the provider (RDS Multi-AZ / Cloud SQL / Patroni).
3. Update the application connection string to the new primary, if necessary (variable `spring.datasource.url`).
4. Restart the application to recreate the HikariCP pool (or wait for `connection-timeout`).
5. Verify health: `curl -u $MANAGEMENT_USER:$MANAGEMENT_PASSWORD http://<app>:8085/actuator/health`.
6. Validate integrity: run a transaction count query for the last minute and compare with traffic patterns.
7. Open an incident to investigate the primary's root cause.

**Rollback:** If the new primary is unstable, revert to the previous one as soon as recovered.

---

### 3.2 PostgreSQL Backup Restore (I01)

**Objective:** Recover data after corruption or database loss.

**Symptoms:** Missing data, corrupted tables, schema integrity errors.

**Prerequisite:** Backup available in object storage bucket (daily pg_dump + WAL archiving).

**Procedure:**
1. Stop the application to prevent writes during restore.
2. Download the most recent valid backup from the bucket (pg_dump + WAL, if PITR needed).
3. Provision a clean PostgreSQL 17 instance.
4. Restore the dump: `psql -U <user> -d <db> < backup.sql`.
5. If PITR is needed: apply archived WAL up to the desired point before corruption.
6. Run Flyway migrations to validate the schema: `./mvnw flyway:migrate -Dspring.profiles.active=prod` (or `validate`).
7. Validate financial integrity: sum account balances and compare with expected total; verify no duplicate transactions (unique idempotency_keys).
8. Restart the application.
9. Release traffic and monitor error metrics.

**Rollback:** If restore fails, discard the instance and try the previous backup.

---

### 3.3 Secret Rotation (I03)

**Objective:** Rotate credentials without interrupting the application.

**Secrets covered:** JWT RSA private key, Efí credentials (client_id/secret), database password, Grafana password, `AUTH_ENCRYPTION_KEY`.

**General Procedure:**
1. Generate the new secret in the secrets manager (Vault / Secrets Manager / KMS).
2. Update the environment reference used by the application (environment variable or secrets manager secret).
3. Restart the application so it reads the new secret at startup (fail-closed if it cannot read).
4. Validate login/authentication and PSP calls (Efí) after restart.
5. Revoke the old secret after the grace period.
6. Remove the old secret from the manager and from old backups, if applicable.

**JWT Key Rotation (dual-parser):**
- The application supports dual parser (current + previous key) during the rotation window (ADR-013).
- Generate a new RSA key pair, publish the public key in JWKS, keep the previous one valid for up to 24h.
- After the window, remove the previous key.

---

### 3.4 JWT RSA Key Rotation (F05 / ADR-013)

**Objective:** Reduce blast radius of private key compromise.

**Procedure:**
1. Generate a new RSA key pair in the secrets manager (I03).
2. Update `JWT_PRIVATE_KEY_PATH`/`JWT_PUBLIC_KEY_PATH` to point to the new pair.
3. Restart the application. JWKS publishes the new public key; dual parser validates tokens signed with the old key during the overlap window.
4. Monitor `auth.login.*` and JWT verification failures.
5. After 24h (or per policy), remove the old key from the secrets manager.
6. Interim: keep permissions `600` (`chmod 600 data/keys/jwt-private.der`) until full migration to KMS/Vault.

---

### 3.5 Webhook IP Allowlist Change (ADR-008)

**Objective:** Update PIX/boleto webhook delivery IPs from Efí Bank without interrupting payments.

**Procedure:**
1. Obtain the new IP(s) from Efí Bank (PSP documentation or notification).
2. Update the `WEBHOOK_EFI_IPS` variable (comma-separated list, CIDR support) in the secrets manager / environment.
3. Restart the application so the `WebhookIpAllowlist` bean reloads the list.
4. Validate: send a test webhook from the new IP and confirm 200 response.
5. Remove old IPs from the allowlist only after confirming Efí no longer uses them.
6. If `X-Forwarded-For` is used, confirm `TRUSTED_PROXY_IPS` includes only trusted proxies (do not allow clients to spoof IP).

---

### 3.6 Fraudulent PIX Credit Incident (VULN-001 / IDOR)

**Objective:** Contain and investigate undue credits resulting from lack of object-level authorization.

**Symptoms:** Balance credited without corresponding payment; source transactions belonging to another user.

**Procedure:**
1. Block the suspicious source account (`POST /accounts/{accountId}/block`) to prevent further outflows.
2. Identify affected transactions in the statement (`GET /accounts/{accountId}/transactions`) and in the audit log (`audit_log`).
3. Reverse the undue credit via manual reversal entry, if possible; otherwise contact Efí Bank for PIX reversal.
4. Verify that `userId` propagated is correct in transaction services (confirmation that IDOR fix is active — VULN-001 already corrected in code).
5. Notify the security team and, if applicable, the Central Bank per regulation.
6. Review access logs to identify the JWT token used in the incident and revoke it (jti blacklist in Redis).

---

### 3.7 Redis Unavailability / Lockout (VERIFY-003)

**Objective:** Maintain security even when Redis is down.

**Application behavior:**
- `TokenBlacklistService`: fail-closed (`auth.redis.fail-open=false`) — revoked tokens are rejected even without Redis.
- `LockoutService`: fail-closed when Redis is unavailable (blocks attempts); database-based lockout (`failed_login_attempts` / `locked_until`) continues working.
- Rate limiting: fail-closed by default.

**Procedure:**
1. Confirm unavailability: `redis-cli -h <redis> ping`.
2. Attempt to restart the container/Redis service: `docker restart redis` (or provider equivalent).
3. If it does not recover, provision a new Redis and reconfigure the endpoint.
4. Monitor login and lockout: users may be temporarily unable to authenticate (fail-closed) — this behavior is intentional (security > availability).
5. After restoration, verify JWT blacklist and rate limiting are operational.

---

### 3.8 PIX/Boleto Webhook Unavailability (VULN-002)

**Objective:** Ensure Efí Bank payment notifications are processed after restoration.

**Procedure:**
1. Confirm the webhook endpoint is receiving traffic (logs from `PixWebhookController`/`BoletoWebhookController`).
2. Verify Efí's source IP is in `WEBHOOK_EFI_IPS` and `TRUSTED_PROXY_IPS` is correct.
3. If webhook was blocked by IP, correct the allowlist and restart the application.
4. Failed payments are published to the Transactional Outbox for retry — check `outbox_events` with PENDING status and reprocess manually if necessary.
5. Verify balances were credited after retry.

---

## 4. Health Checks

Run periodically or after any incident:

```bash
# Application health
curl -u $MANAGEMENT_USER:$MANAGEMENT_PASSWORD http://<app>:8085/actuator/health

# Prometheus metrics
curl -u $MANAGEMENT_USER:$MANAGEMENT_PASSWORD http://<app>:8085/actuator/prometheus | head -n 20

# Database
pg_isready -h <db> -U <user>

# Redis
redis-cli -h <redis> ping
```

---

## 5. Review and Approval

- This runbook is reviewed every quarter and after any severe incident (P1/P2).
- Operations team approval is a prerequisite for production deploy (checklist item 10).
- Changes to this document must be made via pull request in the banking-mvp repository.

---

## 6. References

- `TEST_EXECUTION_REPORT.md` — security review, test results, and consolidated gaps/flaws/weaknesses (VULN-001 to VULN-004, VERIFY-001 to VERIFY-004, I01 to I06, O04, O06, F05)
- README.md — ADR-001 to ADR-017 (architecture decisions)
