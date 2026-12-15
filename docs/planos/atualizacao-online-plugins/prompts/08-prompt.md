# Prompt — Fase 08: Recuperação pós-crash, limpeza, notificação e docs

Você está no workspace `/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod`.
Execute **somente a Fase 08** do plano de atualização online de plugins.

Antes de alterar qualquer arquivo:
1. Leia `.github/skills/executar-plano-atualizacao-online/SKILL.md`.
2. Leia `docs/planos/atualizacao-online-plugins/README.md` e `ESTADO.md`.
3. Leia o plano `docs/planos/atualizacao-online-plugins/08-hardening-recuperacao-docs.md`.
4. Confirme no `ESTADO.md` que as **Fases 01 a 07** estão `[x]`. Se não, pare e
   informe.
5. Marque a Fase 08 como `[~]` no `ESTADO.md` e preserve alterações alheias no
   `git status`.

Escopo: implementar apenas a **Entrega** do plano 08:
- marcador `pending-update.properties` no instalador + `PluginUpdateRecovery`
  chamado no `Main` antes do `PluginLoader.startMonitoring`, restaurando backup
  quando necessário e preservando desativados sem impedir o boot;
- limpeza de `plugin-cache/*.part`/temporários, `prune` e remoção de backups
  corrompidos no startup;
- `PluginUpdateNotificationTracker` em `ui-core` usando `SettingsService` e
  notificação única por plugin/versão na UI;
- atualização da documentação (`docs/atualizacao-online-plugins.md`, `README.md`
  do NexusMod) e coerência com a implementação;
- auditoria final de segurança e regressão completa.

Valide ao final:

```bash
mvn test
mvn -B -DskipTests package
```

Critérios: crash simulado entre backup e instalação restaura versão anterior
válida; marcador de transação concluída apenas é limpo; `.part`/cache/backups
antigos e corrompidos tratados; notificação única por versão; docs refletem o
código; toda a suíte e o pacote passam. Execute e registre o roteiro manual E2E
do plano no `ESTADO.md`.

Encerramento: atualize `ESTADO.md` com todas as fases `[x]`, comando final,
resultado dos testes, critérios de aceite verificados e histórico. Não faça
commit/push sem pedido explícito. Responda com resumo final da feature e
pendências.
