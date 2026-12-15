# Prompt — Fase 04: Instalação transacional, rollback técnico e lock

Você está no workspace `/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod`.
Execute **somente a Fase 04** do plano de atualização online de plugins.

Antes de alterar qualquer arquivo:
1. Leia `.github/skills/executar-plano-atualizacao-online/SKILL.md`.
2. Leia `docs/planos/atualizacao-online-plugins/README.md` e `ESTADO.md`.
3. Leia o plano `docs/planos/atualizacao-online-plugins/04-instalacao-transacional-lock.md`.
4. Confirme no `ESTADO.md` que a **Fase 03** está `[x]`. Se não, pare e
   informe.
5. Marque a Fase 04 como `[~]` no `ESTADO.md` e preserve alterações alheias no
   `git status`.

Escopo: implementar apenas a **Entrega** do plano 04: `PluginOperationLock`,
`PluginUiHooks`, `PluginWatcherSync`, `UpdateResult` e `PluginInstaller`
(`installUpdate`/`rollback` transacionais com backup, stop/dispose/uninstall,
troca atômica, compensação em falha e `prune`); corrigir
`Pf4jOSGiAdapter.installBundle` para parar/dispor o plugin existente antes de
recarregar e preencher `Plugin.homepage`; adaptar `PluginLoader` para usar o
lock em modo leitura e sincronizar o mapa de caminhos quando o instalador troca
o JAR; wiring do lock compartilhado no `Main`. Nunca use `deleteBundle` na
troca (preserva `plugins.disabled`). Mantenha construtores existentes e testes
atuais. Não implemente serviço/UI/download de rede.

Valide ao final:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

Critérios: update ativo e desativado funcionam preservando estado; falha em
qualquer etapa após backup restaura versão/estado anterior; rollback restaura
e é reversível; com watcher ativo, troca com nome de JAR diferente não faz o
`PluginLoader` desinstalar a versão nova; `Pf4jOSGiAdapterInstallTest`
continua verde.

Encerramento: atualize `ESTADO.md` com Fase 04 `[x]`, contratos/hooks criados,
testes executados, próxima fase sugerida (05) e histórico. Não inicie a Fase
05. Não faça commit/push sem pedido explícito.
