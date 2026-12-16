# Estado — Painéis laterais, dock/overlay e ícones de rodapé para plugins

Atualize este arquivo ao final de cada fase executada em sessão separada.
Legenda: `[ ]` pendente · `[~]` em andamento · `[x]` concluído.

## Quadro de fases

| Fase | Arquivo | Status | Data | Resumo / observações |
| --- | --- | --- | --- | --- |
| 1 | [01-contratos-ui-extensoes](01-contratos-ui-extensoes.md) | [x] | 2026-12-16 | Contratos aditivos em `pf4j-common` |
| 2 | [02-rodape-icones-acoes](02-rodape-icones-acoes.md) | [ ] | — | — |
| 3 | [03-painel-lateral-dock-overlay](03-painel-lateral-dock-overlay.md) | [ ] | — | — |
| 4 | [04-exemplo-docs-validacao](04-exemplo-docs-validacao.md) | [ ] | — | — |

## Handoff atual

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
