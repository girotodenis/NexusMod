# Prompt — Fase 03: Painel lateral (dock, overlay e colapso)

Você está no workspace base `/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod`
(repositório `girotodenis/NexusMod`, branch `chat-ia`).

Execute **somente a Fase 03** do plano `docs/planos/paineis-plugins/`.

Antes de alterar qualquer arquivo:
1. Leia `docs/planos/paineis-plugins/README.md`,
   `docs/planos/paineis-plugins/ESTADO.md` e
   `docs/planos/paineis-plugins/03-painel-lateral-dock-overlay.md`.
2. Confirme no `ESTADO.md` que as **Fases 01 e 02** estão `[x]`. Se não, pare e
   informe.
3. Marque a Fase 03 como `[~]` no `ESTADO.md` e preserve alterações alheias no
   `git status`.

Escopo: implementar apenas a **Entrega** da Fase 03 — painel lateral à direita
no `JPanelApp`/`AppController` com os modos `DOCKED` (JSplitPane; abrir encolhe o
conteúdo central; largura arrastável com min/max; fechar restaura) e `OVERLAY`
(ancorado à direita, por cima do conteúdo, sem redimensioná-lo; um ativo por
vez), cabeçalho com título/ícone/fechar, colapso para faixa/ícone
(`collapsible`/`startCollapsed`), abas/seleção para múltiplos contribuidores no
dock, lifecycle `OnInit`/`OnChange`/`OnHide`/`OnDispose`, persistência em
`SettingsService` (`system.sidePanel.<id>.open|width|collapsed`,
`system.sidePanel.active`), registro no `Main`
(`osgiCore.registerPlugin(SidePanelContributor.class, ...)`) e limpeza por
plugin/atualização/remoção. Não implemente exemplo/docs nem altere o
`plugin-chat`.

Valide ao final:

```bash
cd /home/dsgiroto/Projetos/aiterminal/projetos/NexusMod
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

Critérios: `DOCKED` encolhe/restaura o conteúdo; `OVERLAY` não altera bounds do
conteúdo; colapso/expansão e largura persistem; múltiplos painéis com abas;
remoção do plugin descarta controller/painel sem exceção; nenhuma regressão em
menu, configurações, notificações e progresso.

Encerramento: atualize `docs/planos/paineis-plugins/ESTADO.md` marcando a Fase 03
como `[x]` e faça commit local (sem push). Não inicie a Fase 04.
