# Runbook Operacional — banking-mvp

**Versão:** 1.0  
**Branch:** `fix/production-readiness-review`  
**Aplicação:** banking-mvp (monolito modular Java 21 + Spring Boot 4)  
**Escopo:** Procedimentos de operação e resposta a incidentes para ambiente de produção.  
**Armazenamento:** versionado em `docs/runbook.md` (repositório banking-mvp).  
**Revisão:** a cada trimestre ou após qualquer incidente severo (P1/P2).

---

## 1. Contatos de escalação

| Função | Contato | Canal |
|--------|---------|-------|
| Líder de operações | +55 XX XXXX-XXXX | Slack #ops-alerts |
| Plantão backend | +55 XX XXXX-XXXX | Slack #ops-alerts |
| Segurança / infraestrutura | security@empresa.exemplo | E-mail + Slack #sec-ops |
| DBA (PostgreSQL) | dba@empresa.exemplo | E-mail |
| Efí Bank (suporte PSP) | suporte.efi@efipay.com.br | Portal Efí / telefone |

> Definir os contatos reais antes do deploy em produção. Este runbook não entra em vigor sem contatos validados.

---

## 2. Contexto da aplicação

- Banco: PostgreSQL 17 (única instância no deploy inicial; HA em roadmap — I02)
- Cache/estado de segurança: Redis 7
- Observabilidade: Prometheus + Grafana + Jaeger (OTLP)
- Pagamentos: Efí Bank (PIX e boleto) via mTLS (WebClient)
- Autenticação: JWT RS256, chaves em `data/keys/` (interim) — migrar para KMS/Vault (I03)
- Chaves de API, senhas e certificados: variáveis de ambiente / secrets management (I03)

---

## 3. Procedimentos

### 3.1 Failover de PostgreSQL (I02)

**Objetivo:** restaurar escrita/leitura após falha do banco primário.

**Sintomas:** erros de conexão ao banco, timeouts em transações, `CannotAcquireConnectionException`.

**Procedimento:**
1. Confirmar a falha: `pg_isready -h <primário> -U <usuário>`.
2. Se o primário estiver down e houver standby configurado (HA/managed), acionar o failover no provedor (RDS Multi-AZ / Cloud SQL / Patroni).
3. Atualizar o connection string da aplicação para o novo primário, se necessário (variável `spring.datasource.url`).
4. Reiniciar a aplicação para recriar o pool HikariCP (ou aguardar `connection-timeout`).
5. Verificar saúde: `curl -u $MANAGEMENT_USER:$MANAGEMENT_PASSWORD http://<app>:8085/actuator/health`.
6. Validar integridade: executar consulta de contagem de transações no último minuto e comparar com o padrão de tráfego.
7. Abrir incidente para investigar a causa-raiz do primário.

**Rollback:** se o novo primário estiver instável, reverter para o anterior assim que recuperado.

---

### 3.2 Restauração de backup do PostgreSQL (I01)

**Objetivo:** recuperar dados após corrupção ou perda do banco.

**Sintomas:** dados ausentes, tabelas corrompidas, erro de integridade de schema.

**Pré-requisito:** backup disponível no bucket de object storage (pg_dump diário + WAL archiving).

**Procedimento:**
1. Parar a aplicação para evitar escritas durante a restauração.
2. Baixar o backup mais recente válido do bucket (pg_dump + WAL, se PITR necessário).
3. Provisionar uma instância PostgreSQL 17 limpa.
4. Restaurar o dump: `psql -U <usuário> -d <banco> < backup.sql`.
5. Se PITR for necessário: aplicar WAL arquivado até o ponto desejado antes da corrupção.
6. Executar migrations Flyway para validar o schema: `./mvnw flyway:migrate -Dspring.profiles.active=prod` (ou `validate`).
7. Validar integridade financeira: somar saldos das contas e comparar com o total esperado; verificar que não há transações duplicadas (idempotency_keys únicos).
8. Reiniciar a aplicação.
9. Liberar tráfego e monitorar métricas de erro.

**Rollback:** se a restauração falhar, descartar a instância e tentar o backup anterior.

---

### 3.3 Rotação de segredos (I03)

**Objetivo:** rotacionar credenciais sem interrupção da aplicação.

**Segredos abrangidos:** chave privada JWT RSA, credenciais Efí (client_id/secret), senha do banco, senha do Grafana, `AUTH_ENCRYPTION_KEY`.

**Procedimento (geral):**
1. Gerar o novo segredo no gerenciador de secrets (Vault / Secrets Manager / KMS).
2. Atualizar a referência de ambiente usada pela aplicação (variável de ambiente ou segredo do gerenciador).
3. Reiniciar a aplicação para que ela leia o novo segredo no startup (fail-closed se não conseguir ler).
4. Validar login/autenticação e chamadas ao PSP (Efí) após a reinicialização.
5. Revogar o segredo antigo após período de carência (grace period).
6. Remover o segredo antigo do gerenciador e de backups antigos, se aplicável.

**Rotação de chaves JWT (dual-parser):**
- A aplicação suporta parser duplo (chave atual + anterior) durante a janela de rotação (ADR-013).
- Gerar novo par RSA, publicar a pública no JWKS, manter a anterior válida por até 24h.
- Após a janela, remover a chave anterior.

---

### 3.4 Rotação de chaves JWT RSA (F05 / ADR-013)

**Objetivo:** reduzir o blast radius de comprometimento da chave privada.

**Procedimento:**
1. Gerar novo par de chaves RSA no secrets manager (I03).
2. Atualizar `JWT_PRIVATE_KEY_PATH`/`JWT_PUBLIC_KEY_PATH` para apontar ao novo par.
3. Reiniciar a aplicação. O JWKS passa a publicar a nova chave pública; o parser duplo valida tokens assinados com a chave antiga durante a janela de sobreposição.
4. Monitorar `auth.login.*` e falhas de verificação de JWT.
5. Após 24h (ou conforme política), remover a chave antiga do secrets manager.
6. Interim: manter permissões `600` (`chmod 600 data/keys/jwt-private.der`) até a migração completa para KMS/Vault.

---

### 3.5 Alteração da allowlist de IP dos webhooks (ADR-008)

**Objetivo:** atualizar os IPs de entrega de webhook PIX/boleto da Efí Bank sem interromper pagamentos.

**Procedimento:**
1. Obter o(s) novo(s) IP(s) da Efí Bank (documentação do PSP ou notificação).
2. Atualizar a variável `WEBHOOK_EFI_IPS` (lista separada por vírgulas, suporte a CIDR) no secrets manager / ambiente.
3. Reiniciar a aplicação para que o bean `WebhookIpAllowlist` recarregue a lista.
4. Validar: enviar um webhook de teste do novo IP e confirmar retorno 200.
5. Remover IPs antigos da allowlist somente após confirmar que a Efí não os usa mais.
6. Se `X-Forwarded-For` for usado, confirmar que `TRUSTED_PROXY_IPS` inclui apenas proxies confiáveis (não permitir que clientes falsifiquem o IP).

---

### 3.6 Incidente de crédito fraudulento de PIX (VULN-001 / IDOR)

**Objetivo:** conter e investigar créditos indevidos resultado de ausência de autorização objetual.

**Sintomas:** saldo creditado sem pagamento correspondente; transações de origem pertencentes a outro usuário.

**Procedimento:**
1. Bloquear a conta de origem suspeita (`POST /accounts/{accountId}/block`) para evitar novas saídas.
2. Identificar as transações afetadas no extrato (`GET /accounts/{accountId}/transactions`) e no log de auditoria (`audit_log`).
3. Reverter o crédito indevido via lançamento de estorno manual, se possível; caso contrário, contatar a Efí Bank para estorno do PIX.
4. Verificar se o `userId` propagado está correto nos serviços de transação (confirmação de que a correção de IDOR está ativa — VULN-001 já corrigido no código).
5. Notificar a equipe de segurança e, se aplicável, o Banco Central conforme regulamento.
6. Revisar logs de acesso para identificar o token JWT usado no incidente e revogá-lo (blacklist por jti no Redis).

---

### 3.7 Indisponibilidade do Redis / lockout (VERIFY-003)

**Objetivo:** manter a segurança mesmo com o Redis fora do ar.

**Comportamento da aplicação:**
- `TokenBlacklistService`: falha-encerrada (`auth.redis.fail-open=false`) — tokens revogados são rejeitados mesmo sem Redis.
- `LockoutService`: falha-encerrada quando o Redis está indisponível (bloqueia tentativas); o lockout baseado em banco (`failed_login_attempts` / `locked_until`) continua funcionando.
- Rate limiting: falha-encerrada por padrão.

**Procedimento:**
1. Confirmar a indisponibilidade: `redis-cli -h <redis> ping`.
2. Tentar reiniciar o container/serviço Redis: `docker restart redis` (ou equivalente no provedor).
3. Se não recuperar, provisionar um novo Redis e reconfigurar o endpoint.
4. Monitorar login e lockout: usuários podem ficar temporariamente impossibilitados de autenticar (falha-encerrada) — esse comportamento é intencional (segurança > disponibilidade).
5. Após restauração, verificar que o blacklist de JWT e o rate limiting estão operacionais.

---

### 3.8 Indisponibilidade de webhooks PIX/boleto (VULN-002)

**Objetivo:** garantir que notificações de pagamento da Efí Bank sejam processadas após restauração.

**Procedimento:**
1. Confirmar se o endpoint de webhook está recebendo tráfego (logs do `PixWebhookController`/`BoletoWebhookController`).
2. Verificar se o IP de origem da Efí está na `WEBHOOK_EFI_IPS` e se o `TRUSTED_PROXY_IPS` está correto.
3. Se o webhook estava bloqueado por IP, corrigir a allowlist e reiniciar a aplicação.
4. Pagamentos que falharem são publicados no Transactional Outbox para retry — verificar `outbox_events` com status PENDING e reprocessar manualmente, se necessário.
5. Validar que saldos foram creditados após o retry.

---

## 4. Verificações de saúde (health checks)

Executar periodicamente ou após qualquer incidente:

```bash
# Saúde da aplicação
curl -u $MANAGEMENT_USER:$MANAGEMENT_PASSWORD http://<app>:8085/actuator/health

# Métricas Prometheus
curl -u $MANAGEMENT_USER:$MANAGEMENT_PASSWORD http://<app>:8085/actuator/prometheus | head -n 20

# Banco
pg_isready -h <db> -U <usuário>

# Redis
redis-cli -h <redis> ping
```

---

## 5. Revisão e aprovação

- Este runbook é revisado a cada trimestre e após qualquer incidente severo (P1/P2).
- A aprovação da equipe de operações é um pré-requisito para o deploy em produção (checklist item 10 do `HANDOFF_PRODUCAO.md`).
- Alterações neste documento devem ser feitas via pull request no repositório banking-mvp.

---

## 6. Referências

- `docs/HANDOFF_PRODUCAO.md` — handoff de produção e checklist de execução
- `TEST_EXECUTION_REPORT.md` — revisão de segurança, resultados de testes e gaps/flaws/fracassos consolidados (VULN-001 a VULN-004, VERIFY-001 a VERIFY-004, I01 a I06, O04, O06, F05)
- README.md — ADR-001 a ADR-017 (decisões de arquitetura)
