# Estado — Painéis laterais, dock/overlay e ícones de rodapé para plugins

Atualize este arquivo ao final de cada fase executada em sessão separada.
Legenda: `[ ]` pendente · `[~]` em andamento · `[x]` concluído.

## Quadro de fases

| Fase | Arquivo | Status | Data | Resumo / observações |
| --- | --- | --- | --- | --- |
| 1 | [01-contratos-ui-extensoes](01-contratos-ui-extensoes.md) | [x] | 2026-12-16 | Contratos aditivos em `pf4j-common` |
| 2 | [02-rodape-icones-acoes](02-rodape-icones-acoes.md) | [x] | 2026-12-16 | Ícones/menus de plugins no rodapé |
| 3 | [03-painel-lateral-dock-overlay](03-painel-lateral-dock-overlay.md) | [x] | 2026-12-16 | Painel lateral dock/overlay no `ui-core` |
| 4 | [04-exemplo-docs-validacao](04-exemplo-docs-validacao.md) | [ ] | — | — |

## Handoff atual

- **Fase 03 concluída (2026-12-16):** painel lateral dock/overlay/collapse no `ui-core`.
  - `SidePanelWorkspace` (novo container em `com.dsg.ui.componente`): camada base
    para o conteúdo/dock e camada overlay ancorada à direita sobre o conteúdo.
  - `JPanelApp`: painel lateral por contribuidor (`DOCKED` com `JSplitPane`
    redimensionável e limite `minWidth`/`maxWidth`, default de máximo 50% da
    janela; `OVERLAY` sem alterar bounds do conteúdo; no máximo um ativo por
    vez); cabeçalho com ícone/título/fechar e recolher; colapso para faixa de
    36px clicável (`startCollapsed`, `collapsible`); abas ordenadas por
    `order()` para múltiplos `DOCKED`; fechar restaura o layout anterior.
  - `AppController`: `addSidePanel`/`removeSidePanel`/`removeSidePanelsByPlugin`
    por `pluginId` via `PluginContext`; `openSidePanel`, `closeSidePanel`,
    `toggleSidePanel`, `collapseSidePanel`, `expandSidePanel`,
    `isSidePanelOpen`, `isSidePanelCollapsed` (implementando `ControllerRoot`);
    lifecycle `OnInit`/`OnChange` ao mostrar, `OnHide` ao fechar/colapsar/trocar
    aba, `OnDispose` ao remover plugin e ao fechar a janela; limpeza em
    `removeMenuByPlugin`.
  - `AppearanceSettings`: persistência `system.sidePanel.<id>.open|width|collapsed`
    e `system.sidePanel.active`; restauração ao registrar somente se o
    contribuidor existir.
  - `Main`: registro de `SidePanelContributor.class` com `PluginContext.set/clear`.
  - Testes: `SidePanelTest` (12 testes) cobrindo DOCKED encolher/restaurar,
    OVERLAY sem alterar bounds, colapso/expansão por faixa, não colapsável,
    limites de largura, abas/ordem, substituição de overlay, lifecycle,
    persistência/restauração (inclusive contribuidor ausente), remoção por
    plugin e regressão da tela central com painel aberto.
  - Validação: `mvn -B -pl pf4j-common,osgi,ui-core -am test` (23/61/127 testes,
    sem falhas) e `mvn -B -DskipTests package` (BUILD SUCCESS).
  - Próxima fase sugerida: Fase 04 — exemplo/fixture, docs e validação final.

- **Fase 02 concluída (2026-12-16):** ícones e menus de plugins no rodapé.
  - `JPanelApp`: container de ações de plugins entre Logs e Configurações,
    ordenado por `order()`, ícone 16px com tooltip/cursor de mão, clique direto
    via `onAction(root)` ou menu `JPopupMenu` com `menuItems()` recalculado na
    abertura (itens habilitado/desabilitado e separadores), realce por
    `active()`, `refreshFooterActions()`, remoção por id/pluginId fechando o
    popup aberto e substituição sem duplicar ao re-registrar o mesmo id.
  - `AppController`: `addFooterAction(...)` com `pluginId` via `PluginContext`
    (fallback parâmetro), `removeFooterAction`, `removeFooterActionsByPlugin`,
    `refreshFooterActions()` e limpeza de rodapé em `removeMenuByPlugin`.
  - `Main`: registro de `FooterAction.class` com `PluginContext.set/clear`.
  - Testes: `FooterActionsTest` (8 testes) cobrindo posição, ordenação,
    ação direta, popup/separador/desabilitado, realce/refresh, remoção por
    plugin, substituição por id e ícones nativos.
  - Validação: `mvn -B -pl pf4j-common,osgi,ui-core -am test` (23/49/127
    testes, sem falhas) e `mvn -B -DskipTests package` (BUILD SUCCESS).
  - Próxima fase sugerida: Fase 03 — painel lateral dock/overlay.

- **Fase 01 concluída (2026-12-16):** contratos aditivos de extensão de UI em
  `pf4j-common` (`com.dsg.nexusmod.ui`).
  - Contratos: `FooterAction`, `FooterMenuItem`, `SidePanelMode`
    (`DOCKED`/`OVERLAY`), `SidePanelContributor`; métodos `default` aditivos em
    `ControllerRoot` (`refreshFooterActions`, `openSidePanel`,
    `closeSidePanel`, `toggleSidePanel`, `collapseSidePanel`,
    `expandSidePanel`, `isSidePanelOpen`, `isSidePanelCollapsed`).
  - Defaults: `DOCKED`, largura preferida 380, mínima 280, `maxWidth` 0,
    colapsável, `startCollapsed=false`, `order=100`.
  - Nenhuma alteração em `ItemMenu`, `ControllerPlugin`, `ControllerContent`,
    `SettingsContributor`, `osgi`, `ui-core` ou `plugin-chat`; nenhum código
    Swing concreto adicionado.
  - Testes: `UIExtensionContractsTest` (4 testes) cobrindo defaults, separador
    de menu e compatibilidade de implementação fake de `ControllerRoot`.
  - Validação: `mvn -B -pl pf4j-common,osgi,ui-core -am test` (23/41/127
    testes, sem falhas) e `mvn -B -DskipTests package` (BUILD SUCCESS).
  - Próxima fase sugerida: Fase 02 — rodapé com ícones e menus contribuídos por
    plugins.

- **Plano criado (2026-12-16):** somente documentação; nenhum código alterado.
  - Escopo: painel lateral (`DOCKED`/`OVERLAY`, colapsável, redimensionável) e
    ícones/ações de plugins no rodapé à esquerda de Configurações.
  - Fora de escopo: assistente de IA/chat e alterações no `plugin-chat`.
  - Repositório alvo: base `NexusMod` (branch `chat-ia`).
  - Próxima fase sugerida: Fase 01 — contratos de extensão de UI.
  - Observação: o `plugin-chat` mantém alterações locais pendentes
    (`AuditLogPanel`/bump 1.0.2) fora deste plano.
