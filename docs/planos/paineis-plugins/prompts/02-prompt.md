# Prompt — Fase 02: Rodapé com ícones e menus de plugins

Você está no workspace base `/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod`
(repositório `girotodenis/NexusMod`, branch `chat-ia`).

Execute **somente a Fase 02** do plano `docs/planos/paineis-plugins/`.

Antes de alterar qualquer arquivo:
1. Leia `docs/planos/paineis-plugins/README.md`,
   `docs/planos/paineis-plugins/ESTADO.md` e
   `docs/planos/paineis-plugins/02-rodape-icones-acoes.md`.
2. Confirme no `ESTADO.md` que a **Fase 01** está `[x]`. Se não, pare e informe.
3. Marque a Fase 02 como `[~]` no `ESTADO.md` e preserve alterações alheias no
   `git status`.

Escopo: implementar apenas a **Entrega** da Fase 02 — container de ícones de
plugins no rodapé do `JPanelApp` **à esquerda do ícone de Configurações globais**
(entre Logs e ⚙), ordenado por `order()`, com tooltip, clique executando
`onAction` ou abrindo `JPopupMenu` com `menuItems()` recalculados, realce quando
`active()`, `refreshFooterActions()` e remoção/limpeza por plugin; wiring em
`AppController` e no `Main` via `osgiCore.registerPlugin(FooterAction.class, ...)`
com `PluginContext`. Não implemente dock/painel lateral nem altere o
`plugin-chat`.

Valide ao final:

```bash
cd /home/dsgiroto/Projetos/aiterminal/projetos/NexusMod
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

Critérios: ícone aparece no rodapé à esquerda de Configurações; clique executa
ação direta ou abre popup com itens atuais (habilitado/desabilitado/separador);
remoção/atualização do plugin limpa ícone e popup; ícones nativos (Versão,
Logs, ⚙) e plugins existentes sem regressão.

Encerramento: atualize `docs/planos/paineis-plugins/ESTADO.md` marcando a Fase 02
como `[x]` e faça commit local (sem push). Não inicie a Fase 03.
