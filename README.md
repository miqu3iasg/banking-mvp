# banking-mvp

Plataforma bancária brasileira construída com **Spring Boot 4 (Java 21)**, com pagamentos **PIX** instantâneos e **boletos bancários** integrados à API da **Efí Bank**. O projeto foi desenhado em torno de consistência transacional, idempotência e entrega confiável de eventos, requisitos centrais para sistemas financeiros integrados à infraestrutura de pagamentos do Banco Central — e inclui um módulo de **identidade e segurança** completo (JWT RS256 com rotação de chaves, MFA TOTP, API Keys, RBAC e auditoria).

---

## Índice

- [Visão Geral da Arquitetura](#visão-geral-da-arquitetura)
- [Decisões de Design](#decisões-de-design)
- [Fluxos Principais](#fluxos-principais)
- [Modelo de Dados](#modelo-de-dados)
- [Começando](#começando)
- [Variáveis de Ambiente](#variáveis-de-ambiente)
- [Referência da API](#referência-da-api)
- [Architecture Decision Records](#architecture-decision-records)
- [Performance e Operação](#performance-e-operação)
- [Roadmap](#roadmap)

---

## Visão Geral da Arquitetura

O sistema segue uma arquitetura em camadas (**API → Service → Domain → Infrastructure**), com separação clara entre orquestração, regras de negócio e integração com sistemas externos. Os módulos de negócio (`account`, `transaction`, `pix`, `boleto`) são apoiados por módulos transversais: **auth** (identidade e segurança), **compliance** (validação de CPF/CNPJ) e **shared** (idempotência, outbox, observabilidade e resiliência).

```mermaid
flowchart TD
    subgraph "Camada de API (Spring MVC)"
        A[AccountController]
        B[TransactionController / TransactionHistoryController]
        C[PixController / PixWebhookController]
        D[BoletoController / BoletoWebhookController]
        AU[AuthController / ApiKeyController / JwksController]
    end

    subgraph "Segurança (auth)"
        SECFILTER[JwtAuthenticationFilter + ApiKeyAuthenticationFilter]
        JWT[JwtService — RS256 com rotação de chaves]
        MFA[MfaService — TOTP RFC 6238 + AES-256-GCM]
        RT[RefreshTokenService — rotation + token theft detection]
        LOCK[LockoutService / RedisRateLimiter]
    end

    subgraph "Camada de Serviço"
        AS[AccountService]
        TS[DepositService / WithdrawalService / TransferService]
        PS[PixService / PixKeyService]
        BS[BoletoService]
        IS[IdempotentOperationExecutor]
        OP[OutboxProcessor]
        CP[Cpf/CnpjComplianceService]
    end

    subgraph "Domínio"
        ACCT[Account]
        TXN[Transaction]
        PX[PixCharge / PixKey]
        BLT[Boleto]
        IX[IdempotencyKey]
        OX[OutboxEvent]
    end

    subgraph "Infraestrutura"
        GW_EFI[EfiPixGateway mTLS]
        GW_EFI_AUTH[EfiPixAuthGateway — OAuth2 + Caffeine]
        GW_EVP[EfiEvpGateway]
        GW_BLT[EfiBoletoGateway mTLS]
        GW_BR[BrasilApiComplianceGateway]
        JPA[(PostgreSQL 17)]
        CACHE[(Caffeine Cache)]
        REDIS[(Redis 7)]
        SCHED[Schedulers + ShedLock]
        OBS[OpenTelemetry → Jaeger / Prometheus → Grafana]
    end

    AU --> SECFILTER --> JWT & MFA & RT
    LOCK --> REDIS
    A --> AS --> ACCT
    B --> TS --> TXN
    C --> PS --> PX
    D --> BS --> BLT
    B --> IS --> IX
    PS --> GW_EFI
    PS --> GW_EFI_AUTH
    PS --> GW_EVP
    BS --> GW_BLT
    CP --> GW_BR
    IS --> JPA
    PS --> OP --> OX
    GW_EFI_AUTH --> CACHE
    SCHED --> JPA
    TS & PS & BS & IS & OP --> OBS
    ACCT & TXN & PX & BLT & OX & IX --> JPA
    C --> PS
    D --> BS
```

### Stack Técnica

| Camada | Tecnologia | Justificativa |
|---|---|---|
| Runtime | Java 21 | LTS com suporte estendido e virtual threads disponíveis |
| Framework | Spring Boot 4 + Spring MVC | Ecossistema maduro; integração nativa com JPA, Resilience4j e Actuator |
| Cliente HTTP | WebClient (Spring WebFlux) | Gerenciamento de conexões e timeouts superior ao `RestTemplate`; suporte a **mTLS via PKCS#12** |
| Persistência | Spring Data JPA + Hibernate | Mapeamento ORM dos aggregates de domínio |
| Migrations | Flyway | Versionamento determinístico e rastreável do schema |
| Banco de dados | PostgreSQL 17 | Garantias ACID, JSONB, índices parciais e CHECK constraints para invariantes financeiras |
| Cache | Caffeine | Cache in-process de baixa latência para tokens OAuth e consultas de CNPJ |
| Estado distribuído | Redis 7 | Rate limiting atômico (script Lua), blacklist de JWT, lockout e replay protection de TOTP |
| Segurança | Spring Security + JJWT | JWT RS256 assimétrico com rotação de chaves, JWKS, MFA TOTP (RFC 6238), API Keys, RBAC |
| Resiliência | Resilience4j (Retry) + Spring Retry | Backoff exponencial + jitter no PSP; circuit breaker configurado (pendente de ativação) |
| Scheduling | ShedLock (JDBC LockProvider) | Distributed locking para schedulers em deploys multi-instância |
| Observabilidade | Actuator + Prometheus + Grafana + Jaeger + OpenTelemetry | Métricas por domínio, tracing distribuído OTLP e correlação log↔trace |
| Documentação | Springdoc (OpenAPI 3) | Swagger UI gerado a partir do código |

---

## Decisões de Design

| Decisão | Motivação | Trade-off |
|---|---|---|
| **PostgreSQL 17** | Garantias ACID para dados financeiros; JSONB, índices parciais e CHECK constraints | Exige dimensionamento explícito do pool de conexões |
| **Spring MVC + WebClient** | API REST síncrona com cliente HTTP moderno e mTLS para PSPs | Modelo misto exige disciplina no uso de `.block()` |
| **Caffeine (cache local)** | Tokens OAuth em latência sub-milissegundo, sem custo operacional de Redis | Cache não compartilhado entre instâncias |
| **Redis 7 (segurança)** | Estado de segurança compartilhado entre instâncias: rate limiting atômico, blacklist de JWT, lockout progressivo e replay de TOTP | Adiciona componente de infraestrutura com fail-open/fail-closed configurável |
| **JWT RS256 com rotação de chaves** | Assinatura assimétrica verificável via JWKS; parser duplo (atual + anterior) na rotação | Chaves RSA em disco; migração para Vault/KMS recomendada em produção |
| **MFA TOTP in-house (RFC 6238)** | Segredo AES-256-GCM, replay protection por slot no Redis, comparação em tempo constante | Código criptográfico próprio exige testes rigorosos (cobertos) |
| **Transactional Outbox** | Entrega garantida de eventos sem transações distribuídas; dispatcher registry com retry exponencial | Consistência eventual com janela de polling (5s por padrão) |
| **Idempotência via banco** | Retries seguros em todas as operações mutantes; claim via `INSERT ... ON CONFLICT DO NOTHING` + polling winner/loser | Write adicional por request mutante |
| **Optimistic locking** | `@Version` nos aggregate roots; baixo custo em cenários de pouca contenção | Retries sob contenção elevada |
| **Pessimistic locking em transferências** | `SELECT FOR UPDATE` em ordem crescente de UUID elimina deadlocks | Maior tempo de retenção de lock |
| **Flyway para todo o schema** | Histórico versionado e auditável de todas as tabelas | Mudanças de schema exigem migration explícita |
| **Resilience4j (Retry + Circuit Breaker)** | Tolerância a falhas transitórias e isolamento de falhas do PSP | Retries aumentam a carga sobre um PSP já degradado |
| **ShedLock para schedulers** | Jobs de expiração/limpeza seguros em multi-instância; processamento paginado com `REQUIRES_NEW` por item | Dependência da tabela `shedlock` |
| **Sem message broker** | O Outbox substitui Kafka/RabbitMQ, reduzindo complexidade operacional | Throughput limitado ao polling do processor |

---

## Fluxos Principais

### Depósito

O depósito é idempotente por design. O `IdempotentOperationExecutor` atua como gatekeeper: se a chave já foi processada, retorna a resposta armazenada sem tocar no banco financeiro. Somente chaves novas resultam em crédito, executado sob optimistic locking (`@Version`) com retry via `RetryTemplate` dedicado (backoff exponencial + jitter).

```mermaid
sequenceDiagram
    participant C as Cliente
    participant API as TransactionController
    participant IDEM as IdempotentOperationExecutor
    participant DEPS as DepositService
    participant REPO as AccountRepository
    participant ACCT as Account
    participant TXN as TransactionRepository
    participant DB as PostgreSQL

    C->>API: POST /transactions/deposit<br/>X-Idempotency-Key: uuid
    API->>IDEM: execute(key, action)
    IDEM->>IDEM: claimKey(key)?<br/>INSERT ... ON CONFLICT DO NOTHING
    alt Chave já existe
        IDEM->>API: resposta armazenada (TransactionResponse)
        API->>C: 201 + Location
    else Chave nova
        IDEM->>DEPS: deposit(key, request)
        DEPS->>REPO: findById(accountId) + @Version (optimistic lock)
        REPO->>DB: SELECT account
        DB->>REPO: linha da conta
        DEPS->>ACCT: credit(amount)
        ACCT->>ACCT: balance += amount
        DEPS->>TXN: save(Transaction)
        TXN->>DB: INSERT transaction
        DB->>TXN: committed
        DEPS->>IDEM: completeKey(key, response)
        DEPS->>API: TransactionResponse
        API->>C: 201 + Location
    end
```

> 🔄 **Contenção:** se dois depósitos concorrentes atingirem a mesma conta, o optimistic locking (`@Version`) rejeita um deles e o `depositLockRetryTemplate` reexecuta com backoff exponencial + jitter — sem perda de atualização.

---

### Criação de Cobrança PIX

A cobrança é persistida localmente como `PENDING` antes da chamada ao PSP. Isso garante rastreabilidade mesmo diante de timeouts na comunicação com a Efí Bank: o registro existe e pode ser reconciliado.

```mermaid
sequenceDiagram
    participant C as Cliente
    participant API as PixController
    participant IDEM as IdempotentOperationExecutor
    participant SVC as PixService
    participant REPO as PixChargeRepository
    participant GW as EfiPixGateway
    participant AUTH as EfiPixAuthGateway
    participant EFI as Efí Bank API
    participant DB as PostgreSQL

    C->>API: POST /pix/accounts/{id}/charges<br/>X-Idempotency-Key: uuid
    API->>IDEM: execute(key, action)
    alt Hit de idempotência
        IDEM->>API: PixChargeResponse armazenada
        API->>C: 201 + Location
    else Chave nova
        API->>SVC: createCharge(accountId, request, key)
        SVC->>REPO: save(PixCharge{status: PENDING})
        REPO->>DB: INSERT pix_charges
        SVC->>AUTH: getAccessToken()
        AUTH-->>SVC: Bearer token (Caffeine cache)
        SVC->>GW: createCharge(request)
        GW->>EFI: PUT /v2/cob/{txid}
        EFI-->>GW: { location, copyPaste }
        GW-->>SVC: PixChargeCreationResponse
        SVC->>REPO: enrich(qrCode, copyPaste)
        REPO->>DB: UPDATE pix_charges
        SVC->>IDEM: completeKey(key, response)
        SVC->>API: PixChargeResponse
        API->>C: 201 + Location
    end
```

---

### Webhook PIX

O endpoint de webhook é protegido por allowlist de IP (Efí Bank), conforme a especificação do BACEN para notificações PIX. A confirmação do pagamento atualiza a cobrança e credita o saldo da conta de forma atômica.

```mermaid
sequenceDiagram
    participant EFI as Efí Bank
    participant CTRL as PixWebhookController
    participant SVC as PixService
    participant REPO as PixChargeRepository
    participant ACCT as AccountRepository
    participant DB as PostgreSQL

    EFI->>CTRL: POST /v1/pix/webhook/pix<br/>X-Forwarded-For: 34.193.116.226
    CTRL->>CTRL: Verificação de allowlist de IP
    alt IP não autorizado
        CTRL-->>EFI: 403 Forbidden
    else IP autorizado
        CTRL->>SVC: processWebhookPayment(txid, timestamp, idempotencyKey)
        SVC->>REPO: findByTxid(txid)
        REPO->>DB: SELECT pix_charges WHERE txid = ?
        DB->>REPO: linha da PixCharge
        SVC->>SVC: charge.markAsPaid(timestamp)
        SVC->>REPO: save(charge)
        SVC->>ACCT: credita saldo da conta
        ACCT->>DB: UPDATE accounts / INSERT transaction
        DB->>SVC: committed
        CTRL-->>EFI: 200 OK
    end
```

---

### Transferência entre Contas

Transferências concentram a maior contenção do sistema. O `TransferService` adquire locks pessimistas em **ordem crescente de UUID**, técnica clássica de ordenação de recursos que elimina a possibilidade de espera circular entre transferências concorrentes sobre o mesmo par de contas.

```mermaid
flowchart TD
    START[POST /transactions/transfer] --> LOOKUP["Busca conta origem e destino por ID"]
    LOOKUP --> SORT["Ordena UUIDs de forma crescente: min → max"]
    SORT --> LOCK1["Adquire PESSIMISTIC_WRITE lock na conta A (min UUID)"]
    LOCK1 --> LOCK2["Adquire PESSIMISTIC_WRITE lock na conta B (max UUID)"]
    LOCK2 --> VALIDATE["Valida status ACTIVE em ambas as contas"]
    VALIDATE --> CHECK["Verifica saldo da origem >= valor da transferência"]
    CHECK --> DEBIT["Debita conta de origem"]
    DEBIT --> CREDIT["Credita conta de destino"]
    CREDIT --> TXNS["Persiste ambas as Transactions na mesma transação DB"]
    TXNS --> COMMIT["COMMIT"]
    COMMIT --> RESP["201 TransactionResponse (leg de débito)"]
    CHECK -->|Saldo insuficiente| REJECT["422 Insufficient Funds"]
```

---

## Modelo de Dados

O modelo separa entidades de negócio (contas e transações), instrumentos de pagamento (PIX e boletos) e infraestrutura transversal (idempotência e outbox).

```mermaid
erDiagram
    accounts {
        uuid id PK
        char8 account_number UK
        varchar20 type
        varchar20 status
        numeric19_4 balance
        char3 currency_code
        varchar255 holder_name
        varchar18 document_number
        varchar255 email
        timestamptz created_at
        timestamptz updated_at
        uuid created_by
        uuid updated_by
        bigint version
    }

    transactions {
        uuid id PK
        uuid account_id FK
        uuid counterpart_account_id FK "nullable"
        varchar20 type
        varchar20 status
        numeric19_4 amount
        char3 currency_code
        varchar500 description
        varchar255 idempotency_key
        varchar255 reference_id
        timestamptz created_at
        timestamptz updated_at
        uuid created_by
        uuid updated_by
        bigint version
    }

    idempotency_keys {
        varchar100 idempotency_key PK
        text response_body
        varchar20 status
        varchar50 operation_type
        timestamptz created_at
        timestamptz expires_at
    }

    outbox_events {
        uuid id PK
        varchar100 event_type
        varchar255 aggregate_id
        jsonb payload
        varchar20 status
        int attempts
        timestamptz last_attempt_at
        timestamptz processed_at
        timestamptz created_at
    }

    pix_charges {
        uuid id PK
        varchar35 txid UK
        uuid account_id FK
        numeric19_4 amount
        varchar200 payer_name
        varchar14 payer_cpf_cnpj
        text qr_code
        text copy_paste
        varchar20 status
        timestamptz expires_at
        timestamptz paid_at
        timestamptz created_at
        timestamptz updated_at
        uuid created_by
        uuid updated_by
        bigint version
    }

    pix_keys {
        uuid id PK
        uuid account_id FK
        varchar10 type
        varchar77 value
        varchar10 status
        timestamptz created_at
        timestamptz updated_at
        uuid created_by
        uuid updated_by
        bigint version
    }

    boletos {
        uuid id PK
        uuid account_id FK
        varchar200 payer_name
        varchar14 payer_document
        numeric19_4 amount
        date due_date
        varchar500 description
        bigint provider_charge_id UK
        text barcode
        text billet_link
        text pdf_url
        varchar20 status
        timestamptz paid_at
        timestamptz created_at
        timestamptz updated_at
        uuid created_by
        uuid updated_by
        bigint version
    }

    accounts ||--o{ transactions : "origem"
    accounts ||--o{ transactions : "contraparte"
    accounts ||--o{ pix_charges : "cria"
    accounts ||--o{ pix_keys : "registra"
    accounts ||--o{ boletos : "emite"
    transactions ||--o{ idempotency_keys : "identificada por"
    pix_charges ||--o{ outbox_events : "gera"
```

### Modelo de Dados — Autenticação e Auditoria

```mermaid
erDiagram
    users {
        uuid id PK
        varchar email UK
        text password_hash
        varchar status
        boolean mfa_enabled
        text mfa_secret_encrypted
        timestamptz locked_until
        int failed_login_attempts
        timestamptz created_at
        timestamptz deleted_at
    }

    roles {
        uuid id PK
        varchar name UK
        text_array permissions
        boolean mfa_required
    }

    refresh_tokens {
        uuid id PK
        uuid user_id FK
        uuid family_id "cadeia de rotação"
        uuid replaced_by_token_id
        text token_hash
        varchar status
        timestamptz expires_at
    }

    api_keys {
        uuid id PK
        uuid user_id FK
        varchar key_prefix "5 chars para lookup"
        text key_hash
        text_array scopes
        inet allowed_ips
        uuid rotated_from_key_id
        timestamptz expires_at
        timestamptz last_used_at
    }

    audit_log {
        uuid id PK
        varchar event_type
        uuid user_id
        varchar ip_hash "SHA-256 truncado"
        varchar email_hash
        varchar trace_id
        varchar span_id
        jsonb details
        timestamptz created_at
    }

    mfa_backup_codes {
        uuid id PK
        uuid user_id FK
        text code_hash "SHA-256"
        boolean used
        timestamptz used_at
    }

    user_roles {
        uuid user_id FK
        uuid role_id FK
    }

    shedlock {
        varchar name PK
        timestamptz lock_until
        timestamptz locked_at
        varchar locked_by
    }

    users ||--o{ user_roles : ""
    roles ||--o{ user_roles : ""
    users ||--o{ refresh_tokens : ""
    users ||--o{ api_keys : ""
    users ||--o{ audit_log : ""
    users ||--o{ mfa_backup_codes : ""
```

---

## Começando

### Pré-requisitos

- Java 21
- Maven 3.9+ (wrapper incluso: `./mvnw` / `mvnw.cmd`)
- Docker Compose (PostgreSQL 17, Redis 7, Prometheus, Grafana, Jaeger)
- Credenciais sandbox da Efí Bank: client ID, client secret e certificado PKCS#12

### Setup local

**1. Configurar variáveis de ambiente**

```bash
cp .env .env.local
# Preencha em .env.local:
#   - POSTGRES_*
#   - EFI_CLIENT_ID / EFI_CLIENT_SECRET
#   - EFI_CERT_PATH / EFI_CERT_PASSWORD
#   - EFI_WEBHOOK_URL (use ngrok ou similar em desenvolvimento local)
```

**2. Subir a infraestrutura**

```bash
docker compose up -d
```

Isso sobe PostgreSQL 17, Redis 7, Prometheus, Grafana e Jaeger.

**3. Executar a aplicação**

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

**4. Executar os testes**

```bash
# Integração (requer Docker para Testcontainers)
./mvnw test -Dspring.profiles.active=integration-test

# E2E contra o sandbox da Efí Bank (requer credenciais reais)
./mvnw test -Dspring.profiles.active=e2e-test
```

### Endpoints de infraestrutura

| Serviço | Endereço |
|---|---|
| Aplicação | `http://localhost:8085` |
| PostgreSQL | `localhost:5434` |
| Redis | `localhost:6379` |
| Swagger UI | `http://localhost:8085/swagger-ui.html` |
| Health check | `http://localhost:8085/actuator/health` |
| Métricas Prometheus | `http://localhost:8085/actuator/prometheus` |
| Prometheus UI | `http://localhost:9090` |
| Grafana | `http://localhost:3000` |
| Jaeger UI | `http://localhost:16686` |
| Jaeger OTLP (traces) | `localhost:4318` |

---

## Variáveis de Ambiente

| Variável | Obrigatória | Exemplo | Finalidade |
|---|---|---|---|
| `POSTGRES_DB` | Sim | `banking-mvp-db` | Nome do banco de dados |
| `POSTGRES_USER` | Sim | `banking-mvp` | Usuário do banco |
| `POSTGRES_PASSWORD` | Sim | `<senha-forte>` | Senha do banco |
| `EFI_CLIENT_ID` | Sim | `Client_Id_...` | Client ID OAuth da Efí Bank |
| `EFI_CLIENT_SECRET` | Sim | `Client_Secret_...` | Client Secret OAuth da Efí Bank |
| `EFI_CERT_PATH` | Sim | `file:./certs/cert.p12` | Caminho do certificado PKCS#12 |
| `EFI_CERT_PASSWORD` | Não | `<senha-do-certificado>` | Senha do certificado (vazio se não houver) |
| `EFI_WEBHOOK_URL` | Sim | `https://<host-publico>/v1/pix/webhook` | URL pública para callbacks PIX |
| `EFI_PIX_KEY` | Não | `<chave-pix>` | Chave PIX padrão para criação de cobranças |
| `EFI_BOLETO_NOTIFICATION_URL` | Não | `https://<host-publico>/v1/boleto/webhook` | URL de webhook para notificações de boleto |
| `JWT_PRIVATE_KEY_PATH` | Não | `./keys/private.pem` | Caminho da chave privada RS256 |
| `JWT_PUBLIC_KEY_PATH` | Não | `./keys/public.pem` | Caminho da chave pública RS256 |
| `AUTH_ENCRYPTION_KEY` | Sim* | `<base64 de 32 bytes>` | Chave AES-256-GCM para criptografar segredos de TOTP (*obrigatória para MFA) |
| `MANAGEMENT_USER` / `MANAGEMENT_PASSWORD` | Sim | `admin` / `********` | Basic auth do endpoint de métricas (`/actuator/prometheus`) |

---

## Referência da API

Endpoints de negócio requerem `Authorization: Bearer <jwt>` ou `Authorization: Bearer bk_<api-key>` (API Keys com scopes). Endpoints públicos: registro, login, password reset, webhooks (restritos por IP) e JWKS. Acesso administrativo a `/actuator/**` exige a role `ACTUATOR_ADMIN`.

### Autenticação

| Método | Path | Descrição | Público |
|---|---|---|---|
| `POST` | `/api/v1/auth/register` | Registrar usuário (verificação de e-mail) | Sim |
| `POST` | `/api/v1/auth/login` | Login (access + refresh token; MFA quando habilitado) | Sim |
| `POST` | `/api/v1/auth/refresh` | Rotacionar refresh token (reuso revoga a família) | Não |
| `POST` | `/api/v1/auth/logout` | Revogar sessão atual (blacklist por jti no Redis) | Não |
| `POST` | `/api/v1/auth/logout/all` | Revogar todas as sessões do usuário | Não |
| `POST` | `/api/v1/auth/password/reset` | Solicitar reset (token hasheado, TTL 15 min) | Sim |
| `POST` | `/api/v1/auth/password/reset/confirm` | Confirmar reset com token + nova senha | Sim |
| `POST` | `/api/v1/auth/password/change` | Trocar senha autenticado (histórico de 10 senhas) | Não |
| `GET` | `/api/v1/auth/me` | Perfil do usuário autenticado | Não |
| `GET` | `/.well-known/jwks.json` | Chave pública de verificação de JWT (JWKS) | Sim |

### API Keys

| Método | Path | Descrição |
|---|---|---|
| `POST` | `/api/v1/auth/api-keys` | Criar API key (`bk_` + 32 bytes base64url; valor exibido uma única vez) |
| `GET` | `/api/v1/auth/api-keys` | Listar API keys |
| `GET` | `/api/v1/auth/api-keys/{id}` | Detalhar API key |
| `POST` | `/api/v1/auth/api-keys/{id}/rotate` | Rotacionar com grace period |
| `DELETE` | `/api/v1/auth/api-keys/{id}` | Revogar API key |

### Contas

| Método | Path | Descrição |
|---|---|---|
| `POST` | `/accounts` | Abrir nova conta |
| `GET` | `/accounts/{accountId}` | Consultar detalhes da conta |
| `GET` | `/accounts/{accountId}/transactions` | Consultar histórico de transações |
| `POST` | `/accounts/{accountId}/block` | Bloquear conta (`ACTIVE → BLOCKED`) |
| `POST` | `/accounts/{accountId}/unblock` | Desbloquear conta (`BLOCKED → ACTIVE`) |
| `POST` | `/accounts/{accountId}/close` | Encerrar conta (`ACTIVE/BLOCKED → CLOSED`, exige saldo zero) |

<details>
<summary><strong>POST /accounts: exemplo</strong></summary>

**Request:**
```json
{
  "holderName": "Jane Doe",
  "email": "jane@example.com",
  "documentNumber": "12345678901",
  "type": "CHECKING"
}
```

**Response `201 Created`:**
```json
{
  "accountId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
  "accountNumber": "0001-2345",
  "type": "CHECKING",
  "holderName": "Jane Doe",
  "email": "jane@example.com",
  "status": "ACTIVE",
  "balance": 0.00,
  "currency": "BRL",
  "createdAt": "2024-06-15T09:00:00Z"
}
```
</details>

---

### Transações

Todos os endpoints de transação exigem o header `X-Idempotency-Key: <uuid>`.

| Método | Path | Descrição | Idempotente |
|---|---|---|---|
| `POST` | `/transactions/deposit` | Creditar fundos na conta | Sim |
| `POST` | `/transactions/withdrawal` | Debitar fundos da conta | Sim |
| `POST` | `/transactions/transfer` | Transferir fundos entre contas | Sim |

<details>
<summary><strong>POST /transactions/transfer: exemplo</strong></summary>

**Request:**
```json
{
  "originAccountId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
  "destinationAccountId": "1a2b3c4d-5e6f-7a8b-9c0d-1e2f3a4b5c6d",
  "amount": 300.00,
  "currency": "BRL",
  "description": "Pagamento da fatura #123"
}
```

**Response `201 Created`:**
```json
{
  "transactionId": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
  "accountId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
  "counterpartAccountId": "1a2b3c4d-5e6f-7a8b-9c0d-1e2f3a4b5c6d",
  "type": "TRANSFER_DEBIT",
  "amount": 300.00,
  "currency": "BRL",
  "balanceAfter": 700.00,
  "status": "COMPLETED",
  "createdAt": "2024-06-15T12:00:00Z"
}
```
</details>

---

### PIX

| Método | Path | Descrição | Idempotente |
|---|---|---|---|
| `POST` | `/pix/accounts/{accountId}/charges` | Criar cobrança PIX (QR Code) | Sim |
| `GET` | `/pix/accounts/{accountId}/charges/{txid}` | Consultar cobrança PIX | n/a |
| `DELETE` | `/pix/accounts/{accountId}/charges/{txid}` | Cancelar cobrança pendente | n/a |
| `POST` | `/pix/accounts/{accountId}/keys` | Registrar chave PIX | n/a |
| `GET` | `/pix/accounts/{accountId}/keys` | Listar chaves PIX | n/a |
| `DELETE` | `/pix/accounts/{accountId}/keys/{keyId}` | Remover chave PIX | n/a |
| `POST` | `/v1/pix/webhook` | Probe de registro de webhook | n/a |
| `POST` | `/v1/pix/webhook/pix` | Notificação de pagamento PIX (restrito por IP) — credita a conta | n/a |

<details>
<summary><strong>POST /pix/accounts/{accountId}/charges: exemplo</strong></summary>

**Request:**
```json
{
  "amount": 150.00,
  "payerName": "John Doe",
  "payerCpfCnpj": "12345678901"
}
```

**Response `201 Created`:**
```json
{
  "txid": "A1B2C3D4E5F6G7H8I9J0K1L2M3",
  "accountId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
  "amount": 150.00,
  "status": "PENDING",
  "copyPaste": "00020101021226870014br.gov.bcb.pix...",
  "expiresAt": "2024-06-15T11:30:00Z",
  "createdAt": "2024-06-15T11:00:00Z"
}
```
</details>

---

### Boletos

| Método | Path | Descrição | Idempotente |
|---|---|---|---|
| `POST` | `/boletos` | Emitir novo boleto | Sim |
| `GET` | `/boletos/{boletoId}` | Consultar boleto | n/a |
| `POST` | `/v1/boleto/webhook` | Probe de registro de webhook (restrito por IP) | n/a |
| `POST` | `/v1/boleto/webhook/payment` | Notificação de pagamento — re-confirma no provedor antes de creditar | n/a |

<details>
<summary><strong>POST /boletos: exemplo</strong></summary>

**Request:**
```json
{
  "accountId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
  "payerName": "John Doe",
  "payerDocument": "12345678901",
  "amount": 500.00,
  "dueDate": "2024-12-31",
  "description": "Fatura #12345"
}
```

**Response `201 Created`:**
```json
{
  "id": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "providerChargeId": 12345678,
  "payerName": "John Doe",
  "payerDocument": "12345678901",
  "amount": 500.00,
  "dueDate": "2024-12-31",
  "description": "Fatura #12345",
  "barcode": "00000.00000 00000.000000 00000.000000 0 00000000000000",
  "billetLink": "https://boleto.example.com/12345678",
  "pdfUrl": "https://boleto.example.com/pdf/12345678",
  "status": "PENDING"
}
```
</details>

---

## Architecture Decision Records

### ADR-001: Transactional Outbox em vez de publicação direta de eventos

**Contexto.** Operações financeiras não podem perder eventos. Publicar em um broker após o commit cria uma janela de falha: o banco confirma, a publicação falha e o evento se perde.

**Decisão.** Eventos são gravados em `outbox_events` na mesma transação da operação de negócio. O `OutboxProcessor` consulta periodicamente os eventos pendentes, despacha cada um e o marca como processado.

**Benefícios**
- Entrega *at-least-once*, resiliente a falhas da JVM
- Sem transações distribuídas ou 2PC
- Trilha de auditoria consistente por construção

**Trade-offs**
- Latência adicional de até `interval-ms` (padrão 5s)
- Duplicidade possível: consumidores devem ser idempotentes
- Requer rotina de limpeza para registros antigos

---

### ADR-002: Idempotência baseada em banco

**Contexto.** Clientes reenviam requests após timeouts de rede. Sem idempotência, um retry pode creditar um valor duas vezes.

**Decisão.** Toda operação mutante exige o header `X-Idempotency-Key`. A chave, o tipo de operação e a resposta serializada são armazenados em `idempotency_keys` com TTL de 24h. Requests concorrentes com a mesma chave seguem o padrão *claim-winner / await*.

**Benefícios**
- Efeito *exactly-once* dentro da janela de TTL
- Cobre os cenários *crash-after-commit* e *crash-before-reply*
- Replays retornam a resposta original

**Trade-offs**
- Write adicional por request mutante
- Requests concorrentes perdedores aguardam o vencedor, com possibilidade de `IdempotencyTimeoutException`
- Retries após a janela de 24h são tratados como novas operações

---

### ADR-003: Locking pessimista para transferências, otimista para as demais operações

**Contexto.** Transferências concorrentes entre o mesmo par de contas, em sentidos opostos, podem gerar deadlocks se os locks forem adquiridos em ordens diferentes.

**Decisão.** O `TransferService` adquire `PESSIMISTIC_WRITE` em ambas as contas, ordenadas por UUID crescente, antes de qualquer validação ou mutação. Depósitos e saques usam optimistic locking via `@Version`, com até 3 tentativas em caso de conflito.

**Benefícios**
- Eliminação de deadlocks por ordenação determinística de locks
- Garantia de que o saldo não muda entre leitura e escrita

**Trade-offs**
- Maior tempo de retenção de lock em transferências
- Possível serialização em contas com alto volume de transferências concorrentes

---

### ADR-004: WebClient para integração com o PSP

**Contexto.** A aplicação é síncrona (Spring MVC), mas as chamadas à Efí Bank são I/O-bound e se beneficiam de um cliente HTTP moderno.

**Decisão.** Uso de `WebClient` no lugar de `RestTemplate`, com chamadas `.block()` explícitas na fronteira com a camada MVC.

**Benefícios**
- Melhor gerenciamento de conexões e API de timeouts (`Duration.ofSeconds(10)`)
- Caminho aberto para uma evolução reativa

**Trade-offs**
- O `.block()` é uma ponte entre os modelos, não uma arquitetura reativa
- Em escala, exige dimensionamento adequado dos pools de threads

---

### ADR-005: Caffeine em vez de Redis para tokens OAuth

**Contexto.** Os tokens OAuth da Efí Bank expiram em ~3600s e são obtidos via *client credentials* com mTLS.

**Decisão.** Cache do access token em Caffeine, com TTL inferior à expiração real e eviction em respostas 401 do PSP.

**Benefícios**
- Nenhum componente operacional adicional
- Recuperação do token em latência sub-milissegundo

**Trade-offs**
- Cada instância mantém o próprio token
- Renovação reativa (cache miss ou eviction por 401)

---

### ADR-006: MFA enforcement in JWT filter

**Contexto.** The `JwtAuthenticationFilter` validates JWTs but never checks the `requiresMfa` flag returned by `AuthenticationService`. Users with MFA enabled can access protected endpoints using only their password or leaked credentials, without completing the TOTP challenge. This makes MFA purely decorative and exposes financial accounts to unauthorized access.

**Decisão.** After JWT validation in `JwtAuthenticationFilter`, if the user has `requiresMfa=true` and no completed MFA challenge marker exists in the security context, return HTTP 403 before establishing authentication. A new `MfaChallengeService` records a completed TOTP challenge (validated via `MfaService`) as a short-lived Redis-backed marker scoped to the user. Public routes (login, register, password reset) remain unaffected.

**Benefícios**
- MFA is enforced for all protected endpoints, closing security gap F01
- Centralized enforcement in a single filter, not scattered across controllers
- Public authentication routes remain accessible without MFA

**Trade-offs**
- Adds a filter-level check that must be maintained alongside security configuration
- Users with MFA enabled but no TOTP device are blocked until grace period or admin bypass is provided

---

### ADR-007: JWT blacklist fail-closed

**Contexto.** `TokenBlacklistService.isBlacklisted()` returns `false` when Redis is unavailable, allowing revoked tokens (logout, password change, fraud) to remain valid during Redis outages. This makes token revocation unreliable and exposes the system to unauthorized access after a token should have been revoked.

**Decisão.** `TokenBlacklistService.isBlacklisted()` returns `true` (reject) when Redis is unavailable, configured by `auth.redis.fail-open=false` in production. A critical log is emitted when Redis is down. The `blacklistToken` write also logs a warning when Redis is unavailable.

**Benefícios**
- Revoked tokens are always rejected, even during Redis outages, closing security gap F03
- Security takes precedence over availability for revoked tokens
- Critical log alerts operators to Redis outages affecting security

**Trade-offs**
- During a Redis outage, ALL users are blocked from authentication (fail-closed), including legitimate users with valid non-revoked tokens
- Requires Redis monitoring and failover to minimize availability impact

---

### ADR-008: Configurable PIX webhook IPs + trusted proxy

**Contexto.** `PixWebhookController` compares `X-Forwarded-For` against the hardcoded constant `EFI_WEBHOOK_IP = "34.193.116.226"`. If Efí Bank changes their webhook delivery IP, all PIX webhook notifications are rejected with 403. Additionally, there is no webhook signature validation — only IP allowlisting, which is vulnerable to IP spoofing if `X-Forwarded-For` is trusted without a trusted-proxy check.

**Decisão.** Replace the hardcoded `EFI_WEBHOOK_IP` with `WEBHOOK_EFI_IPS` environment variable (comma-separated list). Validate `X-Forwarded-For` only when `remoteAddr` is in a configured trusted-proxy list (`auth.security.trusted-proxy-ips`). Webhook signature/certificate validation is enforced at the infrastructure layer (ALB/Nginx per Efí Bank documentation); the application logs a warning if no signature header is present.

**Benefícios**
- Resilient to Efí Bank IP delivery changes (F04)
- Prevents `X-Forwarded-For` spoofing via trusted-proxy check (O05)
- Configuration-driven, no code change needed when IPs change

**Trade-offs**
- Webhook signature validation is deferred to the infrastructure layer; application only logs a warning if no signature is present
- Requires infrastructure team to configure ALB/Nginx for webhook signature validation

---

### ADR-009: PIX webhook batch partial-failure tolerance

**Contexto.** `PixWebhookController` returns HTTP 500 on the first failed payment in a batch, preventing remaining payments in the same batch from being processed. This can cause PIX payments to be left uncredited if Efí Bank does not retry the batch.

**Decisão.** `PixWebhookController` iterates all payments in the batch independently, catching per-payment exceptions and continuing. It returns 200 if at least one payment was processed; failed payments are published to the Transactional Outbox for retry. Returns 500 only if the entire batch fails to parse.

**Benefícios**
- Each payment is processed or retried; no lost credits (O02)
- Batch isolation: one failing payment does not block others

**Trade-offs**
- Returns 200 even when some payments failed (retry via outbox handles them)
- Slightly more complex controller logic

---

### ADR-010: Idempotency key completion in same transaction

**Contexto.** `IdempotencyService.completeKey()` and `markProcessed()` use `Propagation.REQUIRES_NEW`, committing the idempotency key independently of the business transaction. If the business transaction rolls back after the key is marked `COMPLETED`, the client receives an error but the key is already consumed — a safe retry is impossible.

**Decisão.** Remove `Propagation.REQUIRES_NEW` from `completeKey` and `markProcessed`. Complete the key within the caller's transaction using `TransactionSynchronization.afterCommit`, so the key is only marked `COMPLETED` after the business transaction commits successfully.

**Benefícios**
- Atomicity between business effect and idempotency record (O01)
- Safe retries: if business transaction rolls back, key completion is also rolled back

**Trade-offs**
- Idempotency key lock is held for the duration of the business transaction
- Slightly longer lock contention on high-contention keys

---

### ADR-011: WebClient server certificate validation

**Contexto.** `EfiWebClientConfig.buildMtlsHttpClient()` configures only `keyManager` (client certificate) for mTLS to Efí Bank. It does not configure `trustManager`, so the Efí Bank server certificate is not explicitly validated. This is vulnerable to MITM attacks in corporate proxy/SSL inspection networks.

**Decisão.** Configure `trustManager` in `SslContextBuilder` using the Efí Bank server certificate chain. Client certificate (PKCS#12) remains via `keyManager`.

**Benefícios**
- Mutual TLS validates both client and server (O04)
- Protects against MITM in inspected networks

**Trade-offs**
- Requires managing Efí Bank server certificate truststore
- Certificate rotation requires truststore update

---

### ADR-012: Prod profile by default + ddl-auto=validate + circuit breaker active

**Contexto.** `application.properties` sets `spring.profiles.active=dev`, enabling DEBUG SQL logging, `show-sql=true`, and 100% tracing sampling. `hibernate.ddl-auto=update` can cause schema drift and data loss. Resilience4j circuit breaker is commented out.

**Decisão.** `application.properties` sets `spring.profiles.active=prod`. `application-prod.properties` sets `spring.jpa.hibernate.ddl-auto=validate`, WARN/ERROR logging, `generate_statistics=false`, tracing sampling 0.10. Resilience4j circuit breaker is uncommented and tuned (sliding window 100, failure rate 50%, wait duration 30s).

**Benefícios**
- Prevents accidental debug logging and schema drift in production (F02, F06)
- Circuit breaker protects against PSP failure cascades (O03)

**Trade-offs**
- Dev profile must be explicitly enabled for local development
- Circuit breaker thresholds require tuning in staging before production

---

### ADR-013: JWT keys to secrets management

**Contexto.** JWT RSA keys are stored in `data/keys/` (untracked, no rotation, no KMS). If the private key leaks, all JWTs are compromised.

**Decisão.** Remove `data/keys/` from version control (gitignored). In production, JWT RSA keys are supplied via KMS/Vault/HSM referenced by `JWT_PRIVATE_KEY_PATH`/`JWT_PUBLIC_KEY_PATH`. As an interim step, keys are generated at startup if absent, stored with `chmod 600`, and rotation is triggered by a scheduled job with dual-parser window.

**Benefícios**
- Limits blast radius of key compromise (F05)
- Key rotation reduces exposure window

**Trade-offs**
- Interim step still stores keys on disk (less secure than KMS)
- Requires operational procedures for key backup and rotation

---

### ADR-014: PixService TransactionTemplate standardization

**Contexto.** `PixService` uses `@Transactional` instead of `TransactionTemplate` (unlike `DepositService`, `TransferService`, `BoletoService`). An annotated TODO acknowledges this debt.

**Decisão.** Refactor `PixService.executeCreateCharge` and `executeWebhookPayment` to use `TransactionTemplate` for atomicity between charge persistence, gateway call outcome, and idempotency completion.

**Benefícios**
- Consistency with existing transaction pattern (D01)
- Atomicity between charge persistence and idempotency

**Trade-offs**
- Refactoring effort; risk of introducing transaction boundary bugs

---

### ADR-015: Standardized boleto fault codes

**Contexto.** `BoletoFaultCode` uses mixed `BANKING_BOLETO_00X` prefixes, inconsistent with the `BANKING_<DOM>_<SEQ>` pattern used by other domains.

**Decisão.** Rename `BANKING_BOLETO_00X` prefixes to `BANKING_BOLETO_XXX` following the `BANKING_<DOM>_<SEQ>` pattern.

**Benefícios**
- Uniform error contract across domains (D03)
- Consistent error handling and metrics

**Trade-offs**
- Breaking change for clients parsing boleto fault codes

---

### ADR-016: Application metrics and observability

**Contexto.** No application-level metrics exist for payment, auth, idempotency, or outbox flows. No baseline performance measurement exists.

**Decisão.** Add Micrometer custom meters (counter, timer, histogram) for auth, payments, idempotency, and outbox flows. Expose via existing `/actuator/prometheus` (Micrometer Prometheus registry already in `pom.xml`).

**Benefícios**
- Objective measurement of improvements (O09, G06)
- SLO validation during load tests
- Production observability

**Trade-offs**
- Additional metric cardinality to manage
- Dashboards/alerts deferred to infrastructure change

---

### ADR-017: Load testing with k6

**Contexto.** No load tests exist; only small concurrency tests (CountDownLatch, up to 12 threads). No defined performance SLOs or baseline.

**Decisão.** Add k6 test scenarios for payment endpoints under high concurrency with defined SLOs (login p95 < 200ms, PIX charge p95 < 500ms, webhook p95 < 100ms, etc.). Run against Testcontainers + WireMock Efí sandbox.

**Benefícios**
- Validates system under high concurrency before production (G06)
- Baseline and before/after metrics tracked in `docs/metrics.md`

**Trade-offs**
- k6 execution time added to CI
- SLO thresholds require calibration in staging

---

## Performance e Operação

### Cache

| Cache | Chave | TTL | Eviction |
|---|---|---|---|
| `efi-oauth-token` | `access_token` | 3000s | Manual em resposta 401 do PSP |
| `cnpj` | valor do CNPJ | 3000s | Manual |

### Índices críticos

| Índice | Colunas | Tipo | Finalidade |
|---|---|---|---|
| `idx_transactions_account_created` | `(account_id, created_at DESC)` | B-tree | Histórico de transações e verificação de consistência de saldo |
| `idx_transactions_idempotency` | `(idempotency_key, type)` | Unique | Previne transações duplicadas em retries concorrentes |
| `idx_pix_charges_expiration` | `(expires_at) WHERE status = 'PENDING'` | Partial | Job de expiração varre apenas cobranças pendentes |
| `idx_pix_keys_active_value` | `(value) WHERE status = 'ACTIVE'` | Unique partial | Impõe a regra BACEN de unicidade de chave ativa |
| `idx_outbox_status_created` | `(status, created_at) WHERE status = 'PENDING'` | Partial | Outbox processor consulta apenas eventos pendentes |

### Pool de conexões

O HikariCP é configurado com `maximum-pool-size=10` e `minimum-idle=2`, adequado para uma instância única. Em deploys multi-instância, o dimensionamento deve considerar o limite de conexões do PostgreSQL e o volume esperado de webhooks concorrentes.

### Considerações de escala

- **Outbox:** o processor executa em uma única thread com intervalo configurável; o throughput escala com o ajuste de `interval-ms` e do tamanho do lote.
- **Tokens OAuth:** mantidos por instância; em deploys horizontais, cada instância obtém o próprio token.
- **Jobs agendados:** coordenação multi-instância já implementada via **ShedLock** (JDBC LockProvider, tabela `shedlock`) — apenas uma instância executa cada job por vez, com processamento paginado e `REQUIRES_NEW` por item.
- **Estado de segurança no Redis:** rate limiting, blacklist de JWT e lockout compartilham estado via Redis (script Lua atômico), com comportamento fail-open/fail-closed configurável (`auth.redis.fail-open=false` por padrão).
- **Webhooks PIX:** cada notificação é processada em transação independente, o que isola falhas entre eventos de um mesmo lote.

---

## Roadmap

### Front-end

Está nos planos o desenvolvimento de uma **interface web** para consumo da plataforma, cobrindo:

- Abertura e gestão de contas
- Extrato e histórico de transações
- Depósitos, saques e transferências
- Geração e acompanhamento de cobranças PIX (QR Code e copia e cola)
- Gestão de chaves PIX
- Emissão e consulta de boletos

O front-end consumirá a API REST documentada acima, aproveitando o contrato OpenAPI já exposto via Swagger UI.

### Limitações conhecidas

| Item | Descrição |
|---|---|
| **Circuit breaker** | O Resilience4j circuit breaker está configurado em `application-dev.properties`, mas comentado. Requer tuning de thresholds antes da ativação em produção. |
| **Padronização de fault codes de boleto** | `BoletoFaultCode.java` contém um TODO: fault codes de boleto usam prefixos mistos (`BANKING_BOLETO_00X`) inconsistentes com o restante da base de código. |
| **Notificação de e-mail** | Fluxo de verificação de e-mail e cooldown de reenvio implementados no backend, mas sem integração com provedor de e-mail (SMTP/SES) — tokens são gerados e persistidos, entrega pendente. |
| **Chaves JWT em disco** | Chaves RSA persistidas em `data/keys` com permissões restritas; migração para Vault/KMS recomendada antes de produção. |
