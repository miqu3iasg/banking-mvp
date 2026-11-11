# 🏦 banking-mvp — Destaques Técnicos do Projeto

> Nota de referência para currículo/entrevistas: inventário completo de tecnologias, arquitetura, técnicas, algoritmos e padrões implementados.
> **Escala:** 247 classes Java em `src/main` (~17.4k linhas) + 58 classes de teste (~10.9k linhas), 13 migrações Flyway.

---

## 📌 Visão Geral

- **MVP de plataforma bancária brasileira** com integração real de **pagamentos PIX** e **boletos bancários** via API da **Efí Bank (Gerencianet)**, seguindo a **especificação do BACEN** (Sistema de Pagamentos Instantâneos).
- Construído com **Java 21** + **Spring Boot 4**, arquitetura em **modular monolith** com fronteiras de domínio explícitas (`account`, `transaction`, `pix`, `boleto`, `auth`, `compliance`, `shared`), cada módulo organizado em `api/`, `domain/`, `service/`, `repository/`, `gateway/`, `scheduler/`, `metrics/`, `exception/`.
- Foco em **consistência transacional, idempotência, resiliência e observabilidade** — os requisitos reais de sistemas financeiros.

---

## 🛠️ Stack Tecnológica

- **Java 21** (LTS) + **Spring Boot 4.0.3**: `data-jpa`, `flyway`, `webmvc`, `webflux` (WebClient), `validation`, `security`, `data-redis`, `cache`, `actuator`, `opentelemetry`
- **Spring Cloud 2025.1.0** — Resilience4j (circuit breaker + retry reativo)
- **PostgreSQL 17** com **Flyway** (13 migrações versionadas e comentadas contra a spec BACEN)
- **Redis 7** — rate limiting distribuído, blacklist de tokens, lockout de login, replay protection de TOTP
- **Caffeine** — cache in-process (tokens OAuth, consultas CNPJ)
- **JJWT 0.12** — JWT assíncrono RS256
- **ShedLock 6** — distributed locking para schedulers
- **Spring Retry + AOP** — retry com backoff exponencial e jitter
- **Micrometer + Prometheus + Grafana + Jaeger + OpenTelemetry** — observabilidade completa
- **springdoc-openapi (Swagger UI)** — documentação extensiva via anotações
- **Lombok, commons-codec (Base32), spring-aspects**
- **Testes:** Testcontainers (`@ServiceConnection`), WireMock, Awaitility, JUnit 5
- **Infra local via Docker Compose:** PostgreSQL 17 (com healthcheck), Redis 7, Prometheus (scrape 5s), Grafana, Jaeger all-in-one (OTLP 4318 + UI 16686)

---

## 🏗️ Arquitetura

- **Camadas API → Service → Domain → Infrastructure**, documentada com diagramas **Mermaid** no README (flowchart, sequence diagrams, ER diagram).
- **Ports & Adapters para gateways externos:** interfaces de domínio (`PixGateway`, `BoletoGateway`, `ComplianceGateway`) implementadas por adaptadores HTTP (`EfiPixGateway`, `EfiBoletoGateway`, `BrasilApiComplianceGateway`) — o domínio não conhece HTTP.
- **DTO-gateways como camada anti-corrupção:** records (`PixChargeRequest/Response`, `BoletoIssuanceRequest`) neutralizam o acoplamento aos DTOs do provedor; `CnpjResponseMapper` traduz o payload completo da BrasilAPI (sócios/QSA, CNAEs, endereço).
- **Domain-rich entities:** `Account.credit()/debit()` com invariantes privadas (`requireSufficientFunds`, `requireActive`, `requireZeroBalance`), factories estáticas (`Account.open(...)`, `PixCharge.create(...)`, `Boleto.issue(...)`), construtores protegidos — nada de entidades anêmicas.
- **Event-driven interno:** `TransactionEventPublisher` publica `TransactionCompletedEvent` via `TransactionSynchronization.afterCommit()` (só após o commit do banco); consumido por `@EventListener` + `@Async`.
- **`AuditableEntity` (`@MappedSuperclass`):** JPA Auditing (`@CreatedDate/@LastModifiedBy`), **optimistic locking `@Version` em toda entidade**, `equals/hashCode` por ID.
- **Value Object `Money`:** record com `BigDecimal + Currency ISO 4217`, **scale 4 e arredondamento HALF_EVEN (banker's rounding)**, imutável, rejeita valores negativos, lança `CurrencyMismatchException` em operações entre moedas.
- **Interface `Scheduler`** padronizando todos os jobs (nome, cron, execução).
- **README com ADRs (Architecture Decision Records):** Outbox, Idempotência, Pessimistic vs Optimistic Locking, WebClient bloqueante, Caffeine — cada um com contexto, decisão e trade-offs explícitos (positivos e negativos).

---

## 🔐 Segurança (Auth — o maior módulo, ~40 classes)

- **JWT RS256 assimétrico com rotação de chaves:**
  - Geração e persistência de par **RSA 2048–4096** em disco com permissões de arquivo restritas.
  - **Rotação com parser duplo (chave atual + anterior)** para janela de sobreposição — tokens antigos continuam válidos durante a troca.
  - `kid` no header derivado de **SHA-256 da chave pública**; claims `roles`/`status`/`jti`; validação de `iss`/`aud`.
- **Endpoint JWKS** (`/.well-known/jwks.json`) — exposição da chave pública no padrão para verificação por terceiros.
- **TOTP (RFC 6238/4226) implementado do zero** (`MfaService`):
  - HMAC-SHA1 + **dynamic truncation bit a bit** (§5.3 da RFC), contador big-endian manual, **Base32**, segredo de 160 bits.
  - Segredo **criptografado com AES-256-GCM** antes de persistir; URI `otpauth://totp/` para QR code.
  - **Replay protection por slot de counter no Redis** — marca apenas o slot correspondido (evita invalidar códigos futuros).
  - **Comparação em tempo constante** escrita à mão (mitiga timing attacks).
  - **8 backup codes** com alfabeto sem caracteres ambíguos (0/O, 1/I/l), armazenados como **SHA-256** com índice parcial `WHERE used=FALSE` (validação O(1) — migração V11 converteu de BCrypt para SHA-256 por performance).
- **Senhas:**
  - **BCrypt custo 12** com `SecureRandom` (implementa `PasswordEncoder`).
  - Política configurável: mín. 12 chars, maiúscula/minúscula/dígito/especial, **histórico de 10 senhas**, expiração em 90 dias.
  - **Lista embutida de ~80 senhas comuns** rejeitadas.
  - **Integração HaveIBeenPwned com k-anonymity:** envia apenas os **5 primeiros chars do SHA-1** da senha, com header `Add-Padding` (resistência a análise de tráfego), fail-open/fail-closed configurável.
- **Refresh token rotation com detecção de roubo (token theft):**
  - `familyId` por cadeia de tokens; lock pessimista (`findByIdForUpdate`) com `Isolation.REPEATABLE_READ`.
  - **Reuso de token já rotacionado revoga toda a família** (`FAMILY_REUSE_DETECTED`) — mitigação clássica de sessão hijacking.
  - Cadeia `replaced_by_token_id` para auditoria; limite de 5 sessões concorrentes.
- **API Keys:** formato `bk_` + 32 bytes base64url, **armazenada apenas como hash SHA-256** com prefixo de 5 chars para lookup; **scopes granulares (`SCOPE_*`)**, allowlist de IPs, expiração, **rotação com grace period**, `last_used_at`.
- **Rate limiting distribuído:** **script Lua atômico no Redis** (INCR + EXPIRE) + `RateLimitingFilter` com 3 buckets (geral 100/min, login 10/min, reset 5/h); **IP de cliente só confiado se vier de proxy na allowlist** (rejeita `0.0.0.0/0` explicitamente — anti-spoofing de `X-Forwarded-For`).
- **Lockout progressivo:** contador por hash de IP no Redis com janela de 15 min, lock **exponencial (300s × 2ⁿ até 86400s)**, persistido em `LoginAttempt`.
- **Auditoria com privacidade por design:** todo evento de login audita `ipHash`, `emailHash`, `userAgentHash` (**SHA-256 truncados — PII nunca em claro**), com `trace_id`/`span_id` capturados do MDC; escrita `@Async` + `REQUIRES_NEW` com **executor dedicado que roda a task na thread caller se a fila encher (auditoria nunca é perdida)**.
- **RBAC:** roles com `permissions TEXT[]` no Postgres (4 roles semeados via migração), `mfa_required` por role, `@EnableMethodSecurity(prePostEnabled=true)`.
- **Headers de segurança:** CSP `default-src 'none'`, HSTS preload 1 ano, X-Frame-Options deny, Referrer-Policy, Permissions-Policy; CORS expondo `X-RateLimit-*`.
- **EncryptionService:** **AES-256-GCM** (IV de 12 bytes aleatório, tag de 128 bits, formato `[len|iv|ct]` Base64).
- **Verificação de e-mail:** token hasheado, transição `PENDING_VERIFICATION → ACTIVE`, cooldown de reenvio (5 min, máx 3).
- **Password reset:** token hasheado (SHA-256), TTL 15 min, máx 5 tentativas, **mitigação de timing attack (BCrypt de senha dummy quando o usuário não existe)**.
- **Soft delete estilo GDPR:** tombstone de e-mail (`deleted.<sha256>@deleted.invalid`), revogação de todos os refresh tokens e API keys.
- **Blacklist de tokens em Redis** (jti com TTL = tempo restante do token).

---

## 💰 Lógica Financeira e Pagamentos

- **Ledger transacional com dual-leg:** `Transaction` com tipos (CREDIT, DEBIT, TRANSFER_DEBIT, TRANSFER_CREDIT, PIX_*, BOLETO_PAYMENT), `reference_id` compartilhado entre as duas pernas da transferência, `CHECK (amount > 0)` no banco.
- **Transferência à prova de deadlock** (`TransferService`):
  - **`SELECT ... FOR UPDATE` (PESSIMISTIC_WRITE, lock timeout 2s) adquirido em ordem crescente de UUID** — técnica clássica de ordenação de recursos que elimina espera circular entre transferências concorrentes em direções opostas.
  - Ambas as pernas do ledger na mesma transação DB.
  - Envolto em `RetryTemplate` dedicado que **retrata `OptimisticLockException`/`TransientDataAccessException` como retryable**, com **backoff exponencial + jitter**.
- **Idempotência de nível produção** (`shared/idempotency`):
  - `IdempotentOperationExecutor` genérico `<T>` com **claim via `INSERT ... ON CONFLICT DO NOTHING` nativo** — winner/loser determinístico sem lock explícito.
  - O "loser" da corrida faz **polling da resposta do winner** (100ms × 100 tentativas) e retorna o resultado original; suporta operações `Void`.
  - Entidade `IdempotencyKey` com status PENDING/COMPLETED, retenção 24h, `Clock` injetável; **unique composto `(idempotency_key, type)` nas transações como segunda barreira anti-duplicidade**.
  - **Purge scheduler em lotes de 1000, cap de 500 lotes, sleep entre lotes** — evita lock de tabela gigante, com métricas de cap atingido.
- **Transactional Outbox pattern completo** (`shared/outbox`):
  - Eventos escritos na mesma transação do negócio (payload **JSONB**), processados por polling batchado (50/lote).
  - **Backoff exponencial por tentativa (10s × 2ⁿ, MAX 3 tentativas)**; commit do outcome em `REQUIRES_NEW`.
  - **`OutboxEventDispatcher` como strategy registry** (interface registrada dinamicamente por eventType via injeção de `List<>`).
- **Auditoria financeira com retry via outbox:** falha na auditoria → evento `TRANSACTION_AUDIT_RETRY` no outbox → dispatcher reprocessa (garantia at-least-once).
- **PIX conforme spec BACEN:**
  - **txid** de 26 chars alfanuméricos gerado pela spec; cobrança persistida localmente como `PENDING` **antes** da chamada ao PSP (rastreabilidade mesmo com timeout).
  - **State machine** em `PixChargeStatus.canTransitionTo` (transições válidas explícitas) + exceção dedicada de transição inválida.
  - **Auto-registro de webhook no startup** (`ApplicationReadyEvent` via `PUT /v2/webhook/{chave}`), sandbox-aware.
  - Webhook de pagamento: **validação de IP de origem do PSP**, idempotência por `endToEndId`, crédito em conta + transação ledger + evento pós-commit.
- **Boleto:** emissão one-step (conversão para centavos com `intValueExact`), **re-confirmação do status no provedor antes de creditar (defense in depth)**, state machine em `BoletoStatus` (enum com `Set` abstrato de transições permitidas).
- **Compliance de documentos:** validação de **CPF/CNPJ por dígitos verificadores** implementada do zero + consulta externa à **BrasilAPI** (timeout 3s/5s, cache Caffeine, mapa completo de erros 404/400/5xx).
- **Geração de número de conta:** `SEQUENCE` Postgres + `LPAD(nextval(...), 8, '0')`, com **retry de colisão (3 tentativas)**.
- **Expiração de PIX/Boletos:** schedulers diários (02:00 UTC) **paginados (1000/lote) com `REQUIRES_NEW` por item** — falha em um item não aborta o lote.

---

## 🌐 Integrações Externas

- **Efí Bank (Gerencianet):** Pix API v2 (`/v2/cob`, `/v2/gn/evp`, `/v2/webhook`, `/oauth/token`) e Cobranças v1 (`/v1/charge/one-step`), URLs alternadas por flag sandbox/prod.
- **mTLS de verdade:** `EfiWebClientConfig` carrega **certificado PKCS#12** em `KeyStore` → `KeyManagerFactory` → **Netty `SslContextBuilder`** injetado no `HttpClient` do WebClient; suporta `classpath:`, `file:` e path absoluto; trata placeholder Spring não-resolvido e senha vazia de cert sandbox.
- **OAuth2 client_credentials:** gateways de auth com Basic auth, **token cacheado em Caffeine** e **eviction do cache em 401** (força re-autenticação no retry).
- **Webhooks inbound:** parse de **raw body `byte[]`** (controle total do parse), allowlist de IP, endpoints de probe separados para o handshake de registro do provedor.
- **Retry com classificação de exceções:** `TransientExceptionClassifier` (optimistic lock, transient data access, 401 de gateway) + **6 RetryTemplates nomeados** com backoff exponencial randomizado e `RetryListener` que **emite métricas por tentativa** e carrega contexto tipado (`operation`, `txid`).
- **Fallback de degradação consciente:** fail-open/fail-closed **configurável** para Redis (rate limit, blacklist, lockout).

---

## 📊 Observabilidade

- **Tracing distribuído OpenTelemetry → Jaeger:** `spring-boot-starter-opentelemetry` + bridge Micrometer Observation, export OTLP, sampling 100% em dev.
- **`ObservationFilter` custom:** enriquece spans HTTP de saída com **high-cardinality key-values** extraídos por parsing de URL — `banking.txid`, `banking.pix.key`, `banking.operation`, `banking.cnpj`.
- **`@Observed` (Micrometer)** em todos os serviços de negócio — spans + métricas por método.
- **Métricas de domínio dedicadas** em todos os módulos: `PixMetrics`, `BoletoMetrics`, `TransactionMetrics`, `AccountMetrics`, `AuthMetrics` (contadores eager-registrados para aparecerem no Prometheus desde o boot), `IdempotencyMetrics` (hit/miss, durações, duplicate-commit, purge-capped), `EventListenerMetrics`, `ErrorMetrics` (por exception handler), `RetryMetrics`.
- **Correlação log↔trace:** `trace_id`/`span_id` do MDC persistidos nas colunas da tabela `audit_log`.
- **datasource-micrometer:** métricas por query JDBC/HikariCP observáveis.
- **Prometheus scrape 5s + Grafana + basic auth** no endpoint de métricas.

---

## ⏱️ Scheduling & Confiabilidade

- **ShedLock com JDBC LockProvider** (`@EnableSchedulerLock`, tabela `shedlock`) — schedulers seguros em multi-instância (`lockAtMostFor="PT30M"`).
- **4 schedulers:** Outbox (fixedDelay 5s), Idempotency Purge (cron 00:00), Pix Expiration (02:00 UTC, paginado + `REQUIRES_NEW` por item), Boleto Expiration.
- **Garantias transacionais cirúrgicas:** `REQUIRES_NEW` seletivo (purge, expirer, audit, commit do outbox), eventos pós-`afterCommit`, `@Transactional(noRollbackFor=...)` para **persistir tentativa de login falha antes de lançar a exceção**.
- **Retry com jitter:** `ExponentialRandomBackOffPolicy` em 6 templates nomeados por operação.

---

## 🗄️ Banco de Dados (PostgreSQL 17 — recursos avançados)

- **13 migrações Flyway** comentadas com referências à spec BACEN inline.
- **Índices parciais (partial indexes) — feature avançada do Postgres:**
  - `idx_pix_keys_active_value ... WHERE status='ACTIVE'` (unicidade de chave ativa, permite re-registro pós soft-delete)
  - `idx_pix_charges_expiration ... WHERE status='PENDING'` (job de expiração escaneia apenas pendentes)
  - equivalentes para boletos, outbox (`WHERE status='PENDING'` / `'FAILED'`), backup codes MFA (`WHERE used=FALSE`) e transações (`WHERE reference_id IS NOT NULL`)
- **CHECK constraints** como última linha de defesa de invariantes financeiras: `chk_balance_non_negative`, `chk_amount_positive`, `chk_boleto_payer_state char_length=2`.
- **`gen_random_uuid()` como default de PK**, **JSONB** no outbox, **TEXT[]** para permissions de roles, **TIMESTAMPTZ** em tudo, **COMMENTS ON TABLE/COLUMN/INDEX** documentando semântica.
- **Optimistic locking (`@Version`) em toda entidade** + lock pessimista com timeout para transferências e estados de conta.
- Histórico de correções incrementais visível e rastreado (`V5__fix_audit_columns_cast`, `V9__fix_auth_schema_mismatches`, `V11` conversão BCrypt→SHA-256).

---

## 🧪 Testes (58 classes, ~10.9k linhas)

- **Estratégia em camadas:** unit → integration (Testcontainers/Postgres real) → E2E (contra **sandbox real da Efí Bank** com mTLS e credenciais reais).
- **Hierarquia de suporte customizada:**
  - `AbstractIntegrationTestSupport`: Testcontainers Postgres 17 com **container reuse**, profile dedicado, e **utilitário `runConcurrent()` com CountDownLatch de partida sincronizada** para testes de race condition de 12 threads.
  - `AbstractE2eTestSupport`: RANDOM_PORT + proxy WebTestClient com forwarding HTTP real ao sandbox.
- **Testes de concorrência reais:** depósitos, saques e transferências concorrentes (validando deadlocks e locking na prática).
- **Contract tests da spec BACEN** (`BacenSpec`): `TXID_LENGTH=26`, prefixo EMV `00020101`, domínios de location do PSP — usados nos E2E de Pix, Auth e Boleto.
- **WireMock stubando o pipeline real de mTLS:** truque elegante de `baseUrlOverride` via `@ConfigurationProperties` que **redireciona o WebClient com mTLS para o WireMock sem trocar beans** — testando OAuth retry, 401→eviction de cache, cenários de falha.
- **Webhook integration tests** com HTTP de verdade (validação de allowlist de IP + crédito em conta).
- **10 repository ITs** (auth), unit tests de criptografia (`EncryptionServiceTest`, `HashingServiceTest`, `JwtServiceTest`, `MfaBackupCodeTest`), filtros de segurança testados.
- **Fixtures/builders:** `TestDataFactory` (builder pattern fluente) e `AuthFixture`; **gerador de CPF válido para testes** implementado no suporte (dígitos verificadores).
- `TestcontainersConfiguration` com `@ServiceConnection` para dev local com containers.

---

## 🧠 Técnicas e Algoritmos de Código

- **TOTP RFC 4226 escrito à mão** — dynamic truncation bit a bit, HMAC-SHA1, counter big-endian manual, Base32, comparação constant-time.
- **Script Lua atômico no Redis** para rate limiting (evita race entre INCR e EXPIRE).
- **`INSERT ... ON CONFLICT DO NOTHING`** para claim de idempotência + **polling winner/loser** (evita locks de fila).
- **Ordenação alfabética de UUID para lock ordenado** — anti-deadlock clássico de sistemas bancários.
- **k-anonymity HIBP** com `Add-Padding`.
- **Design patterns aplicados:** Strategy (`OutboxEventDispatcher` registry, `DocumentValidator` CPF/CNPJ, `AccountAction` enum-strategy), State Machine (transições de status Pix/Boleto com exceções dedicadas), Builder (fixtures), Factory Method (entidades), Template Method (estrutura retry→token→call→401-eviction dos gateways).
- **Spec composition** (`StatementSpec` com `Specification.where().and()`) e **default methods em repositories**.
- **`RetryState` custom (`AccountIdRetryState`)** e `RetryListener` com contexto tipado para métricas contextualizadas.
- **Códigos de falha tipados por domínio:** interface `FaultCode` implementada por 7 enums (`BANKING_<DOM>_<SEQ>` + HTTP status), centralizada no `GlobalExceptionHandler` com **ProblemDetail (`application/problem+json`)**, handlers para validação (422 com mapa campo→mensagem), 404/405, falhas de infra e catch-all — **com métricas de erro registradas no próprio handler**.
- **API design:** versionamento por path (`/api/v1/*`), Bean Validation (inclusive no header), controllers com documentação OpenAPI extensiva (fluxos numerados, exemplos JSON por status code, headers `Location`/`X-Idempotency-Key` documentados), paginação via `Pageable` + `JpaSpecificationExecutor`.
- **Git hygiene:** histórico com **47 commits em Conventional Commits** + PRs.

---

## ⭐ Top 10 Destaques (resumo para currículo)

1. **TOTP (RFC 6238) implementado do zero** — HMAC-SHA1 com dynamic truncation, AES-256-GCM no segredo, replay protection por slot no Redis, comparação em tempo constante, backup codes com SHA-256 + índice parcial.
2. **Idempotência de nível produção** — `ON CONFLICT DO NOTHING` para claim, polling winner/loser, purge batchado com métricas, unique composto como segunda barreira.
3. **Transactional Outbox pattern** completo — dispatcher registry por tipo de evento, backoff exponencial, `REQUIRES_NEW` no commit, auditoria financeira com retry via outbox.
4. **Transferência à prova de deadlock** — `SELECT FOR UPDATE` ordenado por UUID + retry de optimistic lock com backoff exponencial e jitter.
5. **Autenticação de nível bancário** — JWT RS256 com rotação de chaves e JWKS, refresh token rotation com detecção de token theft por família, MFA, API keys com scopes e rotação com grace period, lockout exponencial, rate limiting com Lua atômico.
6. **mTLS real com PKCS#12 no WebClient (Netty)** + OAuth2 client_credentials com cache Caffeine e eviction em 401.
7. **Observabilidade completa** — OpenTelemetry → Jaeger com high-cardinality attributes (txid/CNPJ/chave PIX), métricas de domínio em todos os módulos, correlação log↔trace no audit log.
8. **PostgreSQL avançado** — índices parciais, CHECK constraints de invariantes financeiras, JSONB, TEXT[], 13 migrações Flyway comentadas contra a spec BACEN.
9. **Testes de resiliência reais** — concorrência com CountDownLatch sincronizado, Testcontainers com reuse, WireMock no pipeline mTLS real, contract tests da spec BACEN contra sandbox da Efí Bank.
10. **ShedLock + schedulers paginados** com `REQUIRES_NEW` por item — jobs de expiração/limpeza seguros em multi-instância.

---

## 📚 Documentação do Projeto

- **README com diagramas Mermaid** (arquitetura, 4 sequence diagrams de fluxos críticos, ER model completo).
- **5 ADRs escritos** (Outbox, Idempotência, Locking, WebClient, Caffeine) com trade-offs explícitos.
- **Tabelas de trade-offs de decisões, índices críticos, variáveis de ambiente e referência completa da API** com exemplos de request/response por endpoint.
