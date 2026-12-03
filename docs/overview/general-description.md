# General description — banking-mvp

This document explains the **banking-mvp** project to someone who understands software development but does not necessarily know its implementation. It avoids source code details, references to specific classes, and excessive technical jargon. The goal is for the reader to understand what the project does, why it matters, and how its major parts fit together, from a conceptual and functional perspective.

---

## 1. What is banking-mvp

**banking-mvp** is a Brazilian banking platform built as a **modular monolith**. It offers, in a single application, the essential features of a digital account: account opening and management, deposits, withdrawals, transfers between accounts, PIX charges and keys, boleto issuance, and a complete identity and security module.

The platform integrates with external payment systems — specifically the **Efí Bank** API — to process PIX and boletos, and validates tax documents (CPF/CNPJ) through **BrasilAPI**.

---

## 2. Why it exists

The project was born from the need for a foundation for financial systems that integrate with the Central Bank of Brazil's payment infrastructure. In these systems, three requirements are non-negotiable:

- **Transactional consistency:** money must not be duplicated, lost, or left in an inconsistent state due to network or system failures.
- **Idempotency:** when a client resends an operation after a network timeout, it must not be executed twice.
- **Reliable event delivery:** payment notifications (webhooks) must be processed even when the system is temporarily unavailable.

banking-mvp was designed to meet these requirements from the outset, not as an afterthought.

---

## 3. The problem it solves

A simple banking application on a single machine works until the day:

1. **A network operation fails in the middle of a payment.** The client receives an error, but the money may already have been debited. If the client retries, the amount may be debited twice.
2. **An external payment notification arrives while the system is down.** Without a reliable queue, the payment confirmation is lost and the client is not credited.
3. **Two transfers between the same accounts happen at the same time, in opposite directions.** Without concurrency control, a deadlock or incorrect balance can occur.
4. **An access token is stolen or a user is deactivated.** Access must be revoked immediately, even if the session system is temporarily unavailable.

banking-mvp answers these problems with idempotency mechanisms, transactional outbox, ordered resource locking, and secure identity based on JWT with fail-closed revocation.

---

## 4. Target audience

- Developers and teams who need a modular banking platform reference in Java/Spring.
- People interested in understanding how idempotency, transactional outbox, and identity security are implemented in a financial context.
- Anyone who wants to extend the platform with new payment methods, service channels, or a web front-end.

---

## 5. Main objectives

- Offer bank accounts with consistent credit and debit operations.
- Support instant payments (PIX) and bank boletos with integration to payment providers.
- Guarantee that mutating operations are idempotent.
- Guarantee reliable delivery of payment events even under failures.
- Provide complete identity and security: authentication, authorization, MFA, API keys, auditing, and token revocation.
- Validate Brazilian tax documents (CPF/CNPJ).

---

## 6. Main capabilities

### Accounts

- Open checking or savings accounts with holder document validation.
- Query balance and transaction statement.
- Block, unblock, and close accounts.

### Transactions

- Deposit and withdraw funds.
- Transfer funds between accounts, with ordered locking to avoid deadlocks.
- Query transaction history by account.

### PIX payments

- Create PIX charges with QR Code and copy and paste.
- Register, list, and remove PIX keys.
- Receive payment notifications via webhook and credit the destination account.

### Boletos

- Issue bank boletos with barcode, link, and PDF.
- Receive boleto payment notifications.

### Identity and security

- Register and authenticate users (login with JWT, refresh token, logout).
- Password change and reset with history.
- Multi-factor authentication (MFA) based on TOTP.
- API keys with scopes and allowed IPs.
- Role-based access control (RBAC).
- Security event auditing.
- Account blocking after failed login attempts and rate limiting.

### Compliance

- CPF and CNPJ validation via BrasilAPI.

---

## 7. Main use cases

| Use case            | Description                                                                               |
| ------------------- | ----------------------------------------------------------------------------------------- |
| Open account        | A user creates a checking or savings account providing holder, document, type, and email. |
| Deposit             | A client credits funds to their account, idempotently.                                    |
| Withdraw            | A client debits funds from their account, validating sufficient balance.                  |
| Transfer            | A client transfers funds between two accounts, atomically and without deadlocks.          |
| Create PIX charge   | A client generates a PIX charge with QR Code to receive a payment.                        |
| Register PIX key    | A client associates a key (CPF, email, phone, random) with their account.                 |
| Receive PIX payment | The system receives a webhook from the provider and credits the destination account.      |
| Issue boleto        | The system generates a boleto with due date, barcode, and PDF.                            |
| Login with MFA      | A user authenticates and, if MFA is enabled, completes the TOTP challenge.                |
| Revoke access       | A session token is blacklisted and rejected even during session system failures.          |

---

## 8. How users interact with it

End users (clients or integrating systems) interact with the platform through a **REST API** exposed by Spring MVC controllers. The API is automatically documented via OpenAPI (Swagger UI). Authentication is done with **JWT** (Bearer token) or **API keys** (`bk_` prefix). Public endpoints include registration, login, password reset, and payment webhooks (IP-restricted).

Infrastructure operators interact through management endpoints (Actuator): health, Prometheus metrics, and application information.

---

## 9. Main concepts and terminology

- **Account:** a holder's record with balance, type, status, and audit data.
- **Transaction:** a financial movement (deposit, withdrawal, transfer) associated with an account.
- **Idempotency:** guarantee that an operation repeated with the same key has effect only once.
- **Transactional Outbox:** pattern that writes outgoing events to the database in the same transaction as the operation, guaranteeing reliable delivery.
- **PIX:** Central Bank of Brazil's instant payment system.
- **Boleto:** bank collection title with barcode and due date.
- **JWT:** signed access token used for stateless authentication.
- **MFA:** multi-factor authentication (TOTP).
- **API key:** API key for system and integration authentication.
- **Webhook:** external notification received by the system (payment confirmation).

The [`GLOSSARY.md`](../../GLOSSARY.md) gathers these and other definitions in one place.

---

## 10. Limits and limitations

- No web front-end; only the REST API is available. A web front-end is planned.
- No message broker (Kafka/RabbitMQ); event delivery uses transactional outbox polling.
- No multi-tenancy or client isolation in separate databases.
- No real email provider integration (SMTP/SES); verification tokens are generated and persisted, but delivery is pending.
- JWT RSA keys stored on disk (interim); migration to a secrets vault (Vault/KMS) recommended for production.
- No Byzantine fault tolerance or multi-region replication; the database is a single PostgreSQL 17 instance (high availability planned).
- No SQL or secondary indexes beyond those modeled for the financial domain.

---

## 11. Relationship with external systems

- **Efí Bank (PSP):** payment provider for PIX and boletos. Integration uses mTLS (client certificate PKCS#12) and WebClient. Payment webhooks are received and validated by IP allowlist.
- **BrasilAPI:** CPF/CNPJ validation and lookup for compliance.
- **PostgreSQL 17:** main relational database, managed exclusively by Flyway.
- **Redis 7:** shared security state (JWT blacklist, rate limiting, lockout, TOTP replay).
- **Observability:** Prometheus (metrics), Grafana (dashboards), and Jaeger (distributed tracing via OpenTelemetry).

---

## 12. Documentation index

| Document                      | Location                                  | Purpose                                                                   |
| ----------------------------- | ----------------------------------------- | ------------------------------------------------------------------------- |
| README                        | `README.md`                               | Entry point: overview, flows, data model, API, operation, summarized ADRs |
| General description           | `docs/overview/general-description.md`    | Conceptual and functional explanation (this document)                     |
| Technical description         | `docs/overview/technical-description.md`  | Implementation detail, architecture, flows, and data                      |
| Glossary                      | `GLOSSARY.md`                             | Shared domain and technical vocabulary                                    |
| Commit guidelines             | `docs/guides/commit-guidelines.md`        | Commit message conventions                                                |
| Documentation guidelines      | `docs/guides/documentation-guidelines.md` | How to write and maintain documentation                                   |
| Pull request guidelines       | `docs/guides/pull-request-guidelines.md`  | PR workflow                                                               |
| Testing guidelines            | `docs/guides/testing-guidelines.md`       | Testing strategy and practices                                            |
| Coding guidelines             | `docs/guides/coding-guidelines.md`        | Code standards, organization, naming, errors, logging                     |
| Agent instructions (IA)       | `AGENTS.md`                               | Operational guide for AI coding agents                                    |
| Claude Code instructions      | `CLAUDE.md`                               | Context specific to Claude Code                                           |
| Contribution guide            | `CONTRIBUTING.md`                         | How to contribute to the project                                          |
| ADRs (architecture decisions) | `docs/adr/`                               | Recorded architecture decisions                                           |
| ADR template                  | `docs/templates/adr-template.md`          | Template for new ADRs                                                     |
| PR template                   | `.github/PULL_REQUEST_TEMPLATE.md`        | Pull request template                                                     |
