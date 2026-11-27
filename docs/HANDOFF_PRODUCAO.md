# Handoff: Produção e Escala (Millhões de Usuários)

## Status Atual

**Data:** 26/11/2026  
**Branch:** `main`  
**Último commit:** `fa865ae` — `fix: fix PIX and Boleto webhook integration tests`

A aplicação `banking-mvp` é um monolito modular Java 21 + Spring Boot 4.0.3 com pagamentos PIX e boletos via Efí Bank, identidade/segurança (JWT RS256, MFA TOTP, API Keys, RBAC, auditoria), e mecanismos transversais (idempotência, outbox transactional, resiliência, observabilidade).

### ✅ O que já foi implementado (código)

| Área | Item | Status | Comentário |
|------|------|--------|------------|
| Segurança | MFA imposto no filtro JWT | ✅ Feito | `JwtAuthenticationFilter` rejeita usuários com `requiresMfa=true` sem desafio TOTP concluído |
| Segurança | JWT blacklist fail-closed | ✅ Feito | `auth.redis.fail-open=false`; rejeita token quando Redis indisponível |
| Segurança | Webhook PIX IP configurável | ✅ Feito | `WEBHOOK_EFI_IPS` com suporte a CIDR |
| Segurança | Webhook trusted proxy | ✅ Feito | `X-Forwarded-For` confiado apenas se `remoteAddr` em lista de proxies |
| Operacional | Webhook PIX lote parcial | ✅ Feito | Processa todos os pagamentos do lote; falhados vão para outbox |
| Operacional | Circuit breaker ativo | ✅ Feito | Resilience4j ativado e tunado |
| Operacional | Prod profile padrão | ✅ Feito | `spring.profiles.active=prod`; `ddl-auto=validate` |
| Operacional | Email provider (SMTP/SES) | ✅ Feito | `EmailService` + `SmtpEmailService` integrados |
| Operacional | PixService TransactionTemplate | ✅ Feito | Refatorado para uso de `TransactionTemplate` |
| Operacional | Boleto fault codes padronizados | ✅ Feito | `BANKING_BOLETO_XXX` |
| Técnico | pom.xml limpo | ✅ Feito | Remoção da dependência Reactor Resilience4j |
| Técnico | Arquivos IDE removidos do versionamento | ✅ Feito | Adicionados ao `.gitignore` |
| Observabilidade | Métricas Micrometer | ✅ Feito | `auth.login.*`, `pix.charge.timer`, `pix.webhook.timer`, `idempotency.*`, `outbox.*` |
| Testes | k6 load tests | ✅ Feito | Cenários para login, PIX charge, PIX webhook, deposit/transfer |
| Testes | Testes de integração (Testcontainers) | ✅ Feito | 280+ testes passando |
| Documentação | ADRs 006-017 | ✅ Feito | 12 ADRs documentados no README |

---

## 🚨 O QUE AINDA FALTA — BLOQUEADORES DE PRODUÇÃO

Estes itens **impedem** deploy com dados reais e não são resolvidos apenas com código Java:

### 🔴 Crítico — Infraestrutura

| ID | Item | Por que falta | Impacto se não feito |
|----|------|---------------|----------------------|
| **I01** | Backup automático PostgreSQL (pg_dump + WAL archiving) | Não há job de backup, nem ponto de recuperação | Perda total de dados financeiros em caso de falha do banco |
| **I03** | Secrets management (Vault / AWS Secrets Manager / KMS) | Chaves JWT RSA em `data/keys/`; credenciais em `.env` | Comprometimento total de autenticação se chave privada vazar; credenciais expostas |
| **O04** | mTLS: validar certificado do servidor Efí | `EfiWebClientConfig` configura apenas `keyManager` (cliente). Sem `trustManager` | Sujeito a MITM em redes corporativas com proxy de inspeção SSL |

### 🔴 Crítico — Código (pendente)

| ID | Item | Por que falta |
|----|------|---------------|
| F05 | Mover chaves JWT RSA para KMS/Vault/HSM | Interim: `chmod 600` em `jwt-private.der`; rotação automatizada ainda não implementada |

---

## 🟡 O que falta — Alto (pré-produção)

| ID | Item | Referência | Por que falta |
|----|------|------------|---------------|
| **I02** | PostgreSQL com multi-AZ e backup automático | Parte 07 / O08 | Sem alta disponibilidade; perda de dados em falha de AZ |
| **I04** | Prometheus/Grafana com credenciais seguras | Parte 03 O09 | Sem observabilidade operacional |
| **I05** | CI/CD pipeline: build, teste, scan, deploy | Parte 03 O10 / Parte 07 | Deploy manual, sem gate de qualidade |
| **I06** | Runbook operacional | Parte 07 G07 | Operação reativa; sem procedimentos de failover, rotação de chaves, incidente webhook |
| **O06** | HikariCP dimensionado para produção | Parte 03 O06 | Pool fixo em 10 conexões; insuficiente para webhooks concorrentes |

---

## 🟢 O que falta — Médio / Baixo (pós-lançamento)

| ID | Item | Referência |
|----|------|------------|
| L01 | Testes de carga e chaos (Redis/PostgreSQL/Efí falhando) | Parte 03 O09 / Parte 05 G06 |
| L02 | Front-end consumindo a API | Parte 05 G01 |
| L03 | Revisão de métricas e alertas com dados reais | Parte 03 O09 |

---

## 📊 Escala: Suportar Milhões de Usuários

O sistema atual é um **monolito modular**. Para suportar milhões de usuários e alto volume de pagamentos PIX/boletos, são necessárias mudanças arquiteturais além do código existente:

### 1. Arquitetura de Deploy

```
┌─────────────────┐      ┌──────────────────┐      ┌─────────────────┐
│   Internet      │─────►│  Load Balancer   │─────►│  App (k8s/ECS)  │
│   (clientes)    │      │  (Nginx/ALB)     │      │  (N instâncias) │
└─────────────────┘      └──────────────────┘      └────────┬────────┘
                                                             │
                    ┌───────────────────────────────────────┼──────────────────┐
                    ▼                                       ▼                  ▼
               ┌─────────┐                               ┌─────────┐      ┌─────────┐
               │PostgreSQL│                               │  Redis  │      │ Vault   │
               │  17      │   (multi-AZ, replicas)       │   7     │      │ / KMS   │
               └─────────┘                               └─────────┘      └─────────┘
               │                                         │
          ┌────┴────┐                              ┌──────┴──────┐
       ┌────► Read   │                           │   Cache     │
       │   Replicas  │                           │   Layer     │
       └─────────────┘                           └─────────────┘
```

### 2. Camada de Aplicação (Scaling Horizontal)

| Componente | Recomendação | Justificativa |
|------------|--------------|---------------|
| App | Kubernetes (EKS/GKE/AKS) com HPA | Auto-scaling baseado em CPU/memória/requests |
| Replicas | Mínimo 3, escalar conforme carga | Alta disponibilidade e distribuição de carga |
| Health probes | Liveness/readiness em `/actuator/health` | Detecção automática de instâncias doentes |
| Graceful shutdown | `spring.lifecycle.timeout-per-shutdown-phase` | Não perder requisições em deploys |

### 3. Camada de Dados

| Componente | Recomendação | Justificativa |
|------------|--------------|---------------|
| PostgreSQL | Multi-AZ + réplicas de leitura | Alta disponibilidade + offload de consultas |
| Conexões | PgBouncer entre app e banco | Pool de conexões eficiente; evita esgotamento |
| Backups | pg_dump diário + WAL archiving | Recuperação point-in-time |
| Testes | Restore trimestral | Garantir que backups funcionam |

### 4. Camada de Cache/Estado

| Componente | Recomendação | Justificativa |
|------------|--------------|---------------|
| Redis | Cluster ou Elasticache com failover | Alta disponibilidade para blacklist, rate limit, lockout |
| Persistência | AOF/RDB | Não perder blacklist de JWT em reinício |
| Caffeine | Manter por instância | Tokens OAuth locais; não compartilhado (aceitável) |

### 5. Camada de Pagamentos (PIX/Boletos)

| Item | Recomendação | Justificativa |
|------|--------------|---------------|
| Webhooks | Fila de mensagens (SQS/Kafka) + workers | Desacoplar recepção de webhook do processamento; evitar perda em picos |
| Idempotência | Manter banco + considerar Redis para alta taxa | Atual: banco é consistente; para milhões de TPS, avaliar Redis como camada quente |
| Outbox | Manter outbox transactional | Garantia de at-least-once; essencial para integridade financeira |
| Circuit breaker | Manter Resilience4j ativado | Proteção contra falhas do PSP |

### 6. Identidade e Segurança em Escala

| Item | Recomendação | Justificativa |
|------|--------------|---------------|
| JWT | Mover chaves para KMS/Vault | Segurança de chaves em escala |
| MFA | Manter TOTP + Redis para replay protection | Segurança de segundo fator |
| API Keys | Manter RBAC + scopes | Controle de acesso granular |
| Rate limiting | Redis + script Lua | Rate limiting atômico e distribuído |
| Auditoria | Centralizar `AuditLog` em Elasticsearch/Loki | Trilha de auditoria para compliance financeiro |

---

## 📋 Checklist de Produção (Fases)

### Fase 1 — Pré-produção (bloqueadores de segurança) — 🔴 CRÍTICO

| # | Item | Referência | Status |
|---|------|------------|--------|
| P01 | Impor MFA no filtro JWT | F01 | ✅ Feito |
| P02 | Alterar profile padrão para `prod`; criar `application-prod.properties` | F06 | ✅ Feito |
| P03 | Desabilitar `hibernate.ddl-auto=update` em produção | F02 | ✅ Feito |
| P04 | Token blacklist fail-closed (`auth.redis.fail-open=false`) | F03 | ✅ Feito |
| P05 | IP(s) webhook Efí configurável; mTLS/assinatura na infra | F04 | ⚠️ Parcial (IP configurável feito; mTLS servidor falta) |
| P06 | Mover chaves JWT para KMS/Vault/HSM; `chmod 600` interim | F05 | ❌ Não feito |
| P07 | Ativar e tunar circuit breaker Resilience4j | O03 / G02 | ✅ Feito |
| P08 | Implementar provedor de e-mail (SMTP/SES) | O07 / G04 | ✅ Feito |

### Fase 2 — Pré-produção (operacional e integridade) — 🟡 ALTO

| # | Item | Referência | Status |
|---|------|------------|--------|
| P09 | Completar chave idempotência na mesma transação | O01 | ⚠️ Parcial (REQUIRES_NEW mantido; deletePendingKey como fallback) |
| P10 | Webhook PIX: processar lote parcial; outbox para falhados | O02 | ✅ Feito |
| P11 | Configurar `trustManager` no WebClient | O04 | ❌ Não feito |
| P12 | IPs do load balancer em trusted-proxy-ips | O05 | ✅ Feito (código) |
| P13 | Dimensionar HikariCP para produção | O06 | ❌ Não feito |
| P14 | Imagem Docker multi-stage + Dockerfile | O10 | ❌ Não feito |
| P15 | Padronizar fault codes boleto | D03 / G03 | ✅ Feito |
| P16 | Mover contadores MFA para métricas | D02 | ✅ Feito |
| P17 | Revisar `PixService` TransactionTemplate | D01 | ✅ Feito |
| P18 | Commit/restaurar `pom.xml` | D06 | ✅ Feito |
| P19 | Remover arquivos IDE versionados | D05 | ✅ Feito |

### Fase 3 — Infraestrutura e Deploy — 🔴 CRÍTICO

| # | Item | Referência | Status |
|---|------|------------|--------|
| I01 | Backup PostgreSQL automático (pg_dump + WAL) | O08 | ❌ Não feito |
| I02 | Centralização logs (ELK/Loki) + máscara PII | O09 | ❌ Não feito |
| I03 | Secrets management (Vault/Secrets Manager/KMS) | F05 / G05 | ❌ Não feito |
| I04 | Prometheus/Grafana com credenciais de ambiente | O09 | ❌ Não feito |
| I05 | CI/CD: build, teste, scan, deploy | O10 | ❌ Não feito |
| I06 | Runbook operacional | G07 | ❌ Não feito |

### Fase 4 — Pós-lançamento

| # | Item | Referência | Status |
|---|------|------------|--------|
| L01 | Testes de carga (k6) e chaos | G06 | ⚠️ Cenários criados; não executados contra staging |
| L02 | Front-end consumindo API | G01 | ❌ Não feito |
| L03 | Revisar métricas e alertas com dados reais | O09 | ❌ Não feito |

---

## 🎯 Critério de "Pronto para Produção"

O sistema **só pode ser considerado pronto para produção quando**:

1. ✅ Todos os itens 🔴 Crítico (P01-P08, I01, I03) estão concluídos
2. ✅ Validados em ambiente de homologação (staging) espelhando produção
3. ✅ Testes de carga executados com sucesso contra carga simulada de produção
4. ✅ Backup e restore testados
5. ✅ Runbook operacional aprovado pela equipe de operações

---

## 📈 Métricas e SLOs para Produção

| Métrica | SLO | Como medir |
|---------|-----|------------|
| Login p95 | < 200ms | `auth.login.timer` (Micrometer) |
| PIX charge p95 | < 500ms | `pix.charge.timer` |
| PIX webhook p95 | < 100ms | `pix.webhook.timer` |
| Deposit p95 | < 300ms | `transaction.deposit.timer` |
| Transfer p95 | < 400ms | `transaction.transfer.timer` |
| Error rate | < 0.1% | Contadores de erro por endpoint |
| Idempotency contention | < 50ms claim | `idempotency.claim.timer` |
| Exactly-once credit | 100% | Nenhuma duplicação de saldo |
| Circuit breaker | Abertura < 50ms fallback | Resilience4j metrics |

---

## 📝 Próximos Passos Imediatos (Ordem de Prioridade)

1. **Esta semana**: Configurar PostgreSQL com backup (I01) e Redis com persistência (I02)
2. **Esta semana**: Configurar secrets management (Vault/KMS) para chaves JWT e credenciais Efí (I03)
3. **Esta semana**: Configurar `trustManager` no `EfiWebClientConfig` (O04)
4. **Próximas 2 semanas**: Criar Dockerfile e pipeline CI/CD (O10, I05)
5. **Próximas 2 semanas**: Executar testes de carga em staging com k6 (L01)
6. **Próximo mês**: Criar runbook operacional (I06)

---

**Não modifiquei nenhum arquivo de código nesta sessão.** Apenas organizei a documentação e elaborei este relatório de handoff com base em tudo que foi explorado e implementado anteriormente.
