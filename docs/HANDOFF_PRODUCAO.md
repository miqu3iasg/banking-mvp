# Handoff: Pronto para Produção (Deploy Inicial)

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

Estes itens **impedem** deploy com dados reais. Não são resolvidos apenas com código Java; exigem infraestrutura/provisionamento:

### 🔴 Crítico — Infraestrutura (bloqueia deploy)

| ID | Item | O que precisa ser feito | Por que é bloqueador |
|----|------|------------------------|----------------------|
| **I01** | Backup automático PostgreSQL | pg_dump diário + WAL archiving; teste de restore | Perda total de dados financeiros em falha do banco |
| **I03** | Secrets management (Vault / Secrets Manager / KMS) | Mover chaves JWT RSA, credenciais Efí, senhas para secrets management | Chaves privadas em disco = comprometimento total de auth se vazar |
| **O04** | mTLS: validar certificado do servidor Efí | Adicionar `trustManager` no `SslContextBuilder` do `EfiWebClientConfig` | Sujeito a MITM em redes corporativas com proxy SSL |

### 🔴 Crítico — Código (pendente)

| ID | Item | O que precisa ser feito | Por que é bloqueador |
|----|------|------------------------|----------------------|
| **F05** | Mover chaves JWT RSA para KMS/Vault/HSM | Interim: `chmod 600` em `jwt-private.der`; rotação automatizada programada | Chave privada em disco sem rotação = risco total de autenticação |

---

## 🟡 O que falta — Alto (pré-produção)

| ID | Item | O que precisa ser feito | Por que falta |
|----|------|------------------------|---------------|
| **I02** | PostgreSQL com backup automático e alta disponibilidade | Provisionar banco com multi-AZ ou réplica de standby | Sem HA, falha de AZ = indisponibilidade total |
| **I04** | Prometheus/Grafana com credenciais seguras | Credenciais não hardcoded; observabilidade operacional | Sem observabilidade, não se opera em produção |
| **I05** | CI/CD pipeline: build, teste, scan, deploy | Dockerfile + pipeline automatizado | Deploy manual = erro humano, sem gate de qualidade |
| **I06** | Runbook operacional | Procedimentos de failover, rotação de chaves, incidente webhook, fraude | Operação reativa e lenta em incidentes |
| **O06** | HikariCP dimensionado para produção | Ajustar `maximum-pool-size` baseado em conexões PostgreSQL esperadas | Pool de 10 conexões insuficiente para webhooks concorrentes |

---

## 📋 Checklist de Produção — Ordem de Execução

### Semana 1 — Infraestrutura obrigatória (bloqueia deploy)

| # | Item | Referência |
|---|------|------------|
| 1 | Provisionar PostgreSQL 17 com backup automático (pg_dump + WAL) | I01 |
| 2 | Provisionar Redis com persistência (AOF/RDB) | I02 |
| 3 | Configurar secrets management (Vault/Secrets Manager/KMS) para chaves JWT e credenciais Efí | I03 |
| 4 | Configurar `trustManager` no `EfiWebClientConfig` (validar certificado servidor Efí) | O04 |
| 5 | Mover chaves JWT RSA para secrets management (interim: `chmod 600` + rotação programada) | F05 |

### Semana 2 — Build e deploy

| # | Item | Referência |
|---|------|------------|
| 6 | Criar Dockerfile multi-stage da aplicação | P14 / O10 |
| 7 | Criar pipeline CI/CD (build, teste, scan de vulnerabilidade, deploy) | I05 / O10 |
| 8 | Configurar Prometheus/Grafana com credenciais de ambiente | I04 |
| 9 | Dimensionar HikariCP para produção | O06 |

### Semana 3 — Operação

| # | Item | Referência |
|---|------|------------|
| 10 | Criar runbook operacional (failover, rotação de chaves, incidente webhook, resposta a fraude) | docs/runbook.md (I06) |
| 11 | Executar testes de carga em staging com k6 (cenários já criados) | L01 |
| 12 | Validar backup e restore do PostgreSQL | I01 |

---

## 🎯 Critério de "Pronto para Produção"

O sistema **só pode ser considerado pronto para produção quando**:

1. **Todos os itens 🔴 Crítico (I01, I03, O04, F05)** estão concluídos e validados em staging
2. **Todos os itens 🟡 Alto (I02, I04, I05, I06, O06)** estão concluídos
3. **Testes de carga executados com sucesso** em ambiente de staging espelhando produção
4. **Backup e restore testados** (restaurar backup e verificar integridade)
5. **Runbook operacional aprovado** pela equipe de operações

---

## 📈 Métricas e SLOs para Produção

| Métrica | SLO | Como medir |
|---------|-----|------------|
| Login p95 | < 200ms | `auth.login.timer` |
| PIX charge p95 | < 500ms | `pix.charge.timer` |
| PIX webhook p95 | < 100ms | `pix.webhook.timer` |
| Deposit p95 | < 300ms | `transaction.deposit.timer` |
| Transfer p95 | < 400ms | `transaction.transfer.timer` |
| Error rate | < 0.1% | Contadores de erro por endpoint |
| Exactly-once credit | 100% | Nenhuma duplicação de saldo |
| Circuit breaker | Abertura < 50ms fallback | Resilience4j metrics |

---

## ⚠️ Nota sobre Escala

O sistema é um **monolito modular**. Para o deploy inicial, uma única instância com PostgreSQL e Redis provisionados é suficiente. A evolução para múltiplas instâncias, read replicas, filas de mensagens para webhooks e auto-scaling pode ser feita gradualmente à medida que o volume de usuários e transações crescer. Não há necessidade de projetar para milhões de usuários no dia 1.

---

**Não modifiquei nenhum arquivo de código nesta sessão.** Apenas organizei a documentação e elaborei este relatório de handoff com base em tudo que foi explorado e implementado anteriormente.
