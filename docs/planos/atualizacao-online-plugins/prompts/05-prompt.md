# Prompt — Fase 05: Serviço de atualização, rollback e agendamento

Você está no workspace `/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod`.
Execute **somente a Fase 05** do plano de atualização online de plugins.

Antes de alterar qualquer arquivo:
1. Leia `.github/skills/executar-plano-atualizacao-online/SKILL.md`.
2. Leia `docs/planos/atualizacao-online-plugins/README.md` e `ESTADO.md`.
3. Leia o plano `docs/planos/atualizacao-online-plugins/05-servico-atualizacao.md`.
4. Confirme no `ESTADO.md` que as **Fases 02 e 04** estão `[x]` (a Fase 03
   é pré-requisito transitivo). Se não, pare e informe.
5. Marque a Fase 05 como `[~]` no `ESTADO.md` e preserve alterações alheias no
   `git status`.

Escopo: implementar apenas a **Entrega** do plano 05: `AppInfo.VERSION` em
`pf4j-common`; `DefaultPluginUpdateService` em `osgi` implementando
`PluginUpdateService` (single-flight de verificação, status por plugin com
comparação SemVer e `minAppVersion`, `setCatalogUrl` com validação/reset/cache,
`update`/`rollback` integrando downloader/validator/installer, listeners,
`start()`/`close()` com agendador injetável); wiring completo no `Main` com
paths, lock, backup store, client, downloader, installer, `PluginUiHooks`
(remover menus/recarregar na EDT) e `PluginWatcherSync`; overloads aditivos em
`AppController.setAppServices` e `GlobalSettingsController`. Não altere o
visual/UX (Fases 06/07) nem recuperação pós-crash (Fase 08).

Valide ao final:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

Critérios: status de atualização correto; update instala e atualiza status;
plugin desativado continua desativado; rollback restaura e reoferta update;
falhas retornam `PluginUpdateException` sem corromper plugin; verificações
concorrentes compartilham execução; update concorrente rejeitado; offline não
derruba o app; `close()` encerra executores; nenhuma chamada de rede na EDT ou
no construtor; testes offline com `HttpServer` + `app.home` temporário.

Encerramento: atualize `ESTADO.md` com Fase 05 `[x]`, contratos/wiring e
testes executados, próxima fase sugerida (06) e histórico. Não inicie a Fase
06. Não faça commit/push sem pedido explícito.
