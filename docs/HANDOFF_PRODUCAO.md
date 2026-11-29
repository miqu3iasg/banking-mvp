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

## Observações

Todos os itens de gaps, falhas e fraquezas identificados nas revisões de segurança e produção foram consolidados em `TEST_EXECUTION_REPORT.md` (seção 9 — Consolidated Gaps, Flaws and Weaknesses). Este documento é a única fonte de verdade para itens pendentes de resolução antes do deploy em produção.
