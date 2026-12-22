# Coding standards — banking-mvp

This document establishes the engineering, organization, naming, formatting, and design standards of **banking-mvp**. It does not introduce arbitrary rules that conflict with the implementation patterns already present in the codebase; rather, it codifies what the code itself already demonstrates.

This guide is written in **English**.

---

## 1. Engineering principles

- **Financial correctness before speed.** A duplicated operation or incorrect balance costs more than any feature delivered late.
- **One logical change per commit/PR.** Do not mix refactoring with behavior change.
- **Documentation is code.** If your change affects flow, API, data model, or architecture decision, update documentation in the same PR.
- **Do not fabricate evidence.** Do not report metrics, load times, or coverage that do not come from a real execution.

---

## 2. Code organization

The project is a **modular monolith** with packages by domain and layer:

```text
com.miqu3iasg.banking
├── BankingMvpApplication                  # entry point (Spring Boot)
├── account                                # accounts (opening, status, query)
│   ├── api                                # controllers and DTOs
│   ├── domain                             # Account, AccountStatus, AccountType, AccountAction
│   ├── exception                          # AccountAlreadyExistsException, AccountBlockedException, etc.
│   ├── repository                         # AccountRepository (Spring Data JPA)
│   └── service                            # AccountService, AccountMetrics, AccountNumberGenerator, AccountStateTransitions
├── transaction                            # deposit, withdrawal, transfer, history
│   ├── api                                # TransactionController, TransactionHistoryController, DTOs
│   ├── domain                             # Transaction, TransactionStatus, TransactionType
│   ├── exception                          # SameAccountTransferException, InsufficientFundsException
│   ├── audit                              # TransactionAuditService, TransactionEventPublisher
│   ├── listener                           # TransactionEventListener, TransactionRetryListener
│   ├── repository                         # TransactionRepository, StatementSpec
│   └── service                            # DepositService, WithdrawalService, TransferService, OperationType
├── pix                                    # PIX charges, PIX keys, webhook
│   ├── api                                # PixController, PixWebhookController, DTOs
│   ├── config                             # EfiPixProperties
│   ├── domain                             # PixCharge, PixChargeStatus, PixKey, PixKeyStatus, PixKeyType
│   ├── exception                          # PixFaultCode, PixGatewayException, PixKeyAlreadyExistsException
│   ├── gateway                            # PixGateway, EfiPixGateway, EfiPixAuthGateway, EfiEvpGateway, DTOs
│   ├── metrics                            # PixMetrics
│   ├── repository                         # PixChargeRepository, PixKeyRepository
│   ├── scheduler                          # PixChargeExpirer, PixExpirationScheduler
│   └── service                            # PixService, PixKeyService, WebhookRegistrationService
├── boleto                                 # boleto issuance and webhook
│   ├── api                                # BoletoController, BoletoWebhookController, DTOs
│   ├── config                             # EfiBoletoProperties
│   ├── domain                             # Boleto, BoletoStatus, Address
│   ├── exception                          # BoletoFaultCode, BoletoGatewayException, BoletoNotFoundException
│   ├── gateway                            # BoletoGateway, EfiBoletoGateway, EfiBoletoAuthGateway, DTOs
│   ├── metrics                            # BoletoMetrics
│   ├── repository                         # BoletoRepository
│   ├── scheduler                          # BoletoExpirationScheduler
│   └── service                            # BoletoService
├── auth                                   # identity and security
│   ├── api                                # AuthController, ApiKeyController, JwksController, DTOs
│   ├── config                             # AuthConfig, AuthProperties, RedisConfig, SecurityConfig
│   ├── domain                             # User, Role, RoleEntity, RefreshToken, ApiKey, AuditLog, etc.
│   ├── exception                          # AuthenticationException, PasswordException, TokenException, MfaException
│   ├── metrics                            # AuthMetrics
│   ├── repository                         # UserRepository, RoleRepository, ApiKeyRepository, RefreshTokenRepository, AuditLogRepository, etc.
│   ├── security                           # JwtAuthenticationFilter, ApiKeyAuthenticationFilter, JwtService, JwtKeyProvider, RateLimitingFilter, RedisRateLimiter, RefreshTokenService, LockoutService, SecurityErrorHandler, AuthenticatedUser, ApiKeyAuthenticationToken
│   └── service                            # AuthenticationService, UserService, PasswordService, EncryptionService, HashingService, EmailService, SmtpEmailService, MfaService, MfaChallengeService, AuditLogService
├── compliance                             # CPF/CNPJ validation
│   ├── api dto                            # CpfResponse, CnpjResponse
│   ├── config                             # BrasilApiProperties, BrasilApiWebClientConfig
│   ├── document                           # BrazilianDocumentValidator, DocumentValidator
│   ├── exception                          # ComplianceFaultCode, InvalidCpfException, InvalidCnpjException, CnpjNotFoundException, ComplianceServiceUnavailableException
│   ├── gateway                            # ComplianceGateway, BrasilApiComplianceGateway, DTOs
│   ├── mapper                             # CnpjResponseMapper
│   └── service                            # CpfComplianceService, CnpjComplianceService
└── shared                                 # cross-cutting
    ├── audit                              # AuditLog, AuditAction, AuditService, AuditLogRepository, payloads
    ├── config                             # ClockConfig, EfiProperties, EfiWebClientConfig, JacksonConfig, RetryConfig, RetryProperties, TracingConfig, WebhookClientIpResolver, WebhookIpAllowlist, WebhookMtlsConfig, SchedulerLockConfig
    ├── domain                             # AuditableEntity, Money
    ├── exception                          # GlobalExceptionHandler, ErrorResponse, FaultCode, BusinessException, metrics
    ├── idempotency                        # IdempotencyKey, IdempotencyKeyStatus, IdempotentOperationExecutor, IdempotencyService, repositories, metrics, scheduler
    ├── observability                      # TracingAttributes, RetryMetrics, EventListenerMetrics
    └── outbox                             # OutboxEvent, OutboxStatus, OutboxRepository, OutboxProcessor, OutboxEventDispatcher, OutboxEventScheduler
    └── scheduler                          # Scheduler interface
```

**Layer responsibilities:**

- **API (controllers):** receive HTTP requests, validate input (Jakarta Validation), delegate to the service, return responses. Controllers contain no business rules.
- **Service:** transactional orchestration (`@Transactional` or `TransactionTemplate`), calls domain and infrastructure, emits outbox events when applicable.
- **Domain:** entities and value objects that encapsulate business rules (`Account`, `Transaction`, `Money`, etc.).
- **Infrastructure:** JPA repositories, external integration gateways (Efí Bank, BrasilAPI), configurations, adapters.

---

## 3. Naming

- **Java packages:** `com.miqu3iasg.banking.<module>.<layer>` (e.g. `com.miqu3iasg.banking.account.service`).
- **Entity classes:** domain name (`Account`, `Transaction`, `PixCharge`, `PixKey`, `Boleto`, `User`, `Role`).
- **Service classes:** `Service` suffix (`AccountService`, `PixService`, `TransferService`, `DepositService`, `WithdrawalService`, `BoletoService`).
- **API controllers:** `Controller` suffix (`AccountController`, `PixController`, `AuthController`, `TransactionController`, `TransactionHistoryController`).
- **Repositories:** `Repository` suffix (`AccountRepository`, `TransactionRepository`, `PixChargeRepository`, `UserRepository`).
- **Exceptions:** `Exception` suffix (`AccountNotFoundException`, `InsufficientFundsException`, `BusinessException`, `PixGatewayException`).
- **Fault codes:** pattern `BANKING_<DOM>_<SEQ>` (`BANKING_ACCOUNT_001`, `BANKING_TXN_002`, `BANKING_PIX_003`).
- **DTOs:** descriptive names with `Request` / `Response` suffix (`CreateAccountRequest`, `AccountResponse`, `CreatePixChargeRequest`, `PixChargeResponse`). Implemented as `record`s.
- **Cache keys:** `efi-oauth-token`, `cnpj`.
- **Tables:** lowercase, plural (`accounts`, `transactions`, `pix_charges`, `pix_keys`, `boletos`, `idempotency_keys`, `outbox_events`, `users`, `roles`, `api_keys`, `audit_log`, `shedlock`).

> **Known pitfall:** there are two packages with `AccountStatus` — `com.miqu3iasg.banking.auth.domain.AccountStatus` and `com.miqu3iasg.banking.account.domain.AccountStatus` — always use the full package name to avoid ambiguity.

---

## 4. Formatting

- The project follows the default Eclipse/IntelliJ style without an explicit versioned formatter. Maintain consistency with the file being edited.
- Opening braces on the same line as the declaration (conventional Java style).
- Indentation with tabs or spaces consistent with the existing file.
- One class per file; file name equals the public class name.
- Organized imports, no unused imports.

---

## 5. Functions, methods, classes, and modules

- **Short, single-responsibility methods.** A method that needs "and" in its name is doing two things.
- **Services are transactional.** Use `@Transactional` on methods that modify state. `PixService` standardized the use of `TransactionTemplate` (ADR-014) for atomicity between persistence, gateway call outcome, and idempotency completion.
- **DTOs as `record`s.** Immutable, for data transfer between layers and in the API.
- **Entities with JPA auditing.** Extend `AuditableEntity` (`createdBy`, `updatedBy`, `created_at`, `updated_at`) and use `@Version` for optimistic locking.
- **Constructors via `@RequiredArgsConstructor` (Lombok)** for dependency injection by constructor. Do not use field injection (`@Autowired` on fields).
- **Logs via SLF4J (`@Slf4j` through Lombok).** Do not log sensitive data (CPF, password, API key).

---

## 6. Error handling

- `BusinessException` is the base business exception. Each domain defines specific exceptions (`AccountNotFoundException`, `InsufficientFundsException`, `PixKeyNotFoundException`, etc.).
- `FaultCode` and subclasses (`AuthFaultCode`, `PixFaultCode`, `BoletoFaultCode`, `TransactionFaultCode`, `AccountFaultCode`, `CustomerFaultCode`, `ComplianceFaultCode`) standardize codes in the format `BANKING_<DOM>_<SEQ>`.
- `GlobalExceptionHandler` catches exceptions and maps them to `ErrorResponse` (HTTP status, code, message).
- Do not swallow exceptions silently. Always throw, log, or handle intentionally.
- In services, unexpected exceptions cause transaction rollback (`@Transactional` rolls back by default on `RuntimeException`).

---

## 7. Logging

- Use SLF4J (`@Slf4j` via Lombok).
- Levels: `INFO` for significant business events (account opened, transfer completed), `WARN` for recoverable situations (duplicate document, existing idempotency key), `ERROR` for unexpected failures.
- Do not log sensitive data (full CPF, password, API key, token, certificate). Use masking or hashing when needed (the audit log already stores truncated `ip_hash` and `email_hash`).
- In production (`prod`), root level is `WARN` and the application package is `WARN`; avoid `DEBUG` in critical paths.

---

## 8. Configuration management

- Configuration via `application.properties`, `application-dev.properties`, `application-prod.properties`, and environment variables.
- Spring profiles: `dev` (development), `prod` (production, default), `integration-test`, `e2e-test`, `auth-test`.
- **Flyway is the sole schema owner.** In production, `spring.jpa.hibernate.ddl-auto=validate`. Never use `update` in production (CI has a `dev-profile-guard` that blocks the build if `spring.profiles.active=dev` is detected for a production deploy target).
- Domain-specific properties live in `@ConfigurationProperties` classes (e.g. `EfiProperties`, `AuthProperties`, `RetryProperties`, `BrasilApiProperties`).
- Do not commit secrets: `data/`, `certs/`, and `.env` are in `.gitignore`.

---

## 9. Dependency management

- Maven with parent `spring-boot-starter-parent 4.0.3`; Java 21.
- Prefer Spring Boot starters (`spring-boot-starter-data-jpa`, `spring-boot-starter-webmvc`, etc.).
- Versions managed by Spring Boot / Spring Cloud BOM whenever possible. Fixed versions only when necessary (e.g. `commons-codec 1.19.0`, `wiremock-standalone 3.6.0`, `awaitility 4.2.0`, `shedlock 6.3.0`).
- Test dependencies have `test` scope (Testcontainers, WireMock, Awaitility, Spring Boot Test slices).
- Lombok is `optional` and excluded from the fat jar (`spring-boot-maven-plugin`).
- Do not add dependencies without justification.

---

## 10. Abstraction and encapsulation

- **Gateway interfaces** (`PixGateway`, `BoletoGateway`, `ComplianceGateway`) abstract external providers. Concrete implementations (`EfiPixGateway`, `EfiBoletoGateway`, `BrasilApiComplianceGateway`) are in the `gateway` subpackage.
- **Spring Data JPA repositories** abstract persistence. Services do not call `EntityManager` directly.
- **Value objects** (`Money`) encapsulate concepts without their own identity.
- Do not leak external domain types (e.g. JPA entities) into the API; use DTOs.

---

## 11. Comments and code documentation

**All code must be documented via JavaDocs.** This is non-negotiable:

- **Every class** must have a class-level JavaDoc explaining its responsibility, its role in the layer, and its invariants.
- **Every method** must have a JavaDoc explaining:
  - What it does and what it returns.
  - Parameters and their constraints.
  - Thrown exceptions and the `FaultCode` they carry.
  - Transactional behavior (whether it runs inside `@Transactional`, `TransactionTemplate`, or `REQUIRES_NEW`).
  - Concurrency and thread-safety guarantees.
- **Every decision or behavior that is not obvious in the code** must be documented:
  - Hidden flows (e.g. scheduler-triggered retries, cache eviction on 401, outbox dispatch).
  - Hidden dependencies (e.g. Redis availability for JWT blacklist fail-closed, external PSP reachability).
  - Non-obvious ordering (e.g. lock acquisition order in `TransferService`).
  - Links to the relevant ADR or `README.md` section where the decision is recorded (`@see ADR-0003`).

Use standard Javadoc tags (`@param`, `@return`, `@throws`, `@see`).

Comments explain **why**, not what. Link to the ADR or relevant `README.md` section for non-obvious decisions.
Formats persisted (tables `idempotency_keys`, `outbox_events`, overall schema) are documented in the `README.md` (data model).
Do not duplicate method signatures in comments.

---

## 12. Performance considerations

- JPA queries use `@Query` or derived methods with appropriate indexes (as documented in the `README.md`, Critical Indexes section).
- Caffeine cache for OAuth tokens (`efi-oauth-token`, TTL 3000s) and CNPJ lookups (`cnpj`, TTL 3000s).
- Retry with exponential backoff + jitter for PSP calls (avoids thundering herd).
- Paginated processing in schedulers where needed; expiration runs each item in `REQUIRES_NEW`, outbox processes a batch in one transaction.

---

## 13. Security considerations

- Stateless API (`SessionCreationPolicy.STATELESS`), authentication via JWT or API Key.
- JWT RS256 signed with private key, verified via JWKS (`/.well-known/jwks.json`). Key rotation with dual-parser window.
- JWT blacklist fail-closed (`auth.redis.fail-open=false`): revoked tokens rejected even during Redis unavailability.
- MFA TOTP (RFC 6238), secret encrypted with AES-256-GCM, replay protection per slot in Redis, constant-time comparison.
- Rate limiting and lockout via Redis (atomic Lua script).
- PIX/boleto webhooks protected by IP allowlist + trusted-proxy check (`WebhookIpAllowlist`, `WebhookClientIpResolver`).
- mTLS to Efí Bank: client certificate PKCS#12 (`keyManager`) + server certificate validation (`trustManager`, ADR-011).
- Security headers: HSTS, CSP, X-Content-Type-Options, Referrer Policy, Permissions Policy, frame-options deny.
- Management endpoints (`/actuator/**`) require role `ACTUATOR_ADMIN`.
- Do not commit secrets (`data/`, `certs/`, `.env` in `.gitignore`).

---

## 14. Anti-patterns and practices to avoid

- Do not use `RestTemplate`; use `WebClient` for external HTTP calls.
- Do not use `ddl-auto=update` nor enable the `dev` profile in production.
- Do not change lock acquisition order in `TransferService` (deadlock risk — ADR-003).
- Do not remove `Propagation`/`TransactionSynchronization` from `IdempotencyService.completeKey` without understanding atomicity (ADR-010).
- Do not log sensitive data (CPF, password, API key, card number).
- Do not commit directly to `main`; use branches and PRs.
- Do not force-push to `main`.
- Do not use `Thread.sleep` in tests for synchronization.
- Do not swallow exceptions silently.
- Do not duplicate transaction/idempotency logic in each service; use `IdempotentOperationExecutor` and `OutboxProcessor`.

---

## 15. Examples from the codebase

**Service with `@Transactional` and idempotency (`DepositService` pattern):**

```java
@Transactional
public TransactionResponse deposit(UUID accountId, BigDecimal amount, String idempotencyKey, UUID userId) {
    return idempotentOperationExecutor.execute(idempotencyKey, "DEPOSIT", TransactionResponse.class, () -> {
        Account account = accountRepository.findById(accountId).orElseThrow(...);
        account.credit(amount);
        accountRepository.save(account);
        Transaction transaction = transactionRepository.save(...);
        return TransactionResponse.from(transaction);
    });
}
```

**Transfer with ordered pessimistic locking (`TransferService` — ADR-003):**

```java
// UUIDs ordered: min → max, to avoid deadlocks
UUID first = min(originId, destinationId);
UUID second = max(originId, destinationId);
Account a = accountRepository.findByIdForUpdate(first);  // PESSIMISTIC_WRITE
Account b = accountRepository.findByIdForUpdate(second);
// ... validate, debit, credit, persist
```

**Exception and fault code:**

```java
public class InsufficientFundsException extends BusinessException {
    public InsufficientFundsException(UUID accountId, BigDecimal amount, BigDecimal balance) {
        super(AccountFaultCode.INSUFFICIENT_FUNDS.getCode(),
            "Insufficient balance on account " + accountId);
    }
}
```

**GlobalExceptionHandler mapping to `ErrorResponse`:**

```java
@ExceptionHandler(BusinessException.class)
public ResponseEntity<ErrorResponse> handleBusiness(BusinessException ex) {
    ErrorResponse error = new ErrorResponse(ex.getErrorCode(), ex.getMessage());
    return ResponseEntity.status(ex.getHttpStatus()).body(error);
}
```
