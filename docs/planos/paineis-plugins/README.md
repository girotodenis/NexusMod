# Plano de execução — Painéis laterais, dock/overlay e ícones de rodapé para plugins

## Objetivo final

Dar aos plugins duas formas de UI, escolhidas pelo desenvolvedor do plugin, e um
ponto de extensão para ícones/ações no rodapé do app:

1. **Tela central (comportamento atual):** o plugin declara `ItemMenu` +
   `ControllerContent` (ou `ControllerPlugin`) e a tela ocupa a área central de
   conteúdo (`showContent`), mantendo cabeçalho, menu lateral e rodapé.
2. **Painel lateral:** o plugin declara `SidePanelContributor` e escolhe o modo:
   - `DOCKED` (padrão): painel ao lado do conteúdo com `JSplitPane`; abrir
     encolhe/redimensiona o conteúdo central, largura arrastável e fechar devolve
     o espaço;
   - `OVERLAY`: painel ancorado à direita flutuando **por cima** do conteúdo
     principal, sem redimensioná-lo (estilo drawer).
   - Ambos podem ser **colapsáveis** (`collapsible`, padrão `true`): recolher para
     uma faixa/ícone estreito na borda e expandir ao clicar; estado (aberto,
     colapsado e largura) persistido por painel.
3. **Rodapé:** o plugin declara `FooterAction` para aparecer como ícone à
   esquerda do ícone de Configurações globais; o clique executa uma ação direta
   ou abre um menu (`FooterMenuItem`) definido pelo plugin; estado ativo/realce e
   remoção automática ao desinstalar/atualizar.

Fora desta linha de trabalho: assistente de IA, chat, geração/instalação de
plugins por IA e alterações no `plugin-chat`. O foco é apenas a infraestrutura de
UI extensível na base.

## Pré-requisitos já entregues

- Base atual (`pf4j-common`, `osgi`, `ui-core`) com `ItemMenu`, `ControllerPlugin`,
  `SettingsContributor`, `ThemeContributor`, `SettingsService`, `JPanelApp`,
  `AppController` e `ControllerRoot`.
- Fases 01–07 do plano [plugin de IA](../README.md) concluídas e suíte verde
  (não são dependência funcional, apenas garantia de base estável).
- Correção do `AuditLogPanel`/bump local do `plugin-chat` permanece como está;
  não é tocada por este plano.

## Regras gerais para todas as fases

1. Cada fase termina com compilação e testes verdes:
   `mvn -B -pl pf4j-common,osgi,ui-core -am test`,
   `mvn -B -DskipTests package` e `mvn -B -DskipTests install` (base).
2. Mudanças em módulos base são **aditivas e compatíveis** com construtores,
   assinaturas e plugins existentes (`default` em interfaces, overloads
   preservados).
3. Nenhuma fase quebra atualização online, backup/rollback, locks, telas
   existentes, carregamento de plugins (hot deploy) nem o bootstrap.
4. UI exclusivamente na EDT; ações demoradas do plugin continuam por conta do
   próprio plugin (fora da EDT).
5. Não alterar APIs públicas existentes (`ControllerRoot` só ganha métodos
   `default`; `ItemMenu`/`Module`/`ControllerContent` preservados).
6. Testes headless, sem internet, com fixtures locais e diretórios temporários.
7. Cada fase lê `README.md`, `ESTADO.md` e o arquivo da fase; ao final atualiza o
   `ESTADO.md` com status, contratos, testes e handoff.
8. Prompts prontos para execução por sessão em [`prompts/`](prompts/README.md).

## Ordem das fases

| Ordem | Fase | Entrega coesa | Depende de |
| --- | --- | --- | --- |
| 1 | [01-contratos-ui-extensoes](01-contratos-ui-extensoes.md) | Contratos aditivos: `FooterAction`/`FooterMenuItem`, `SidePanelContributor`/`SidePanelMode`, extensões no `ControllerRoot` | — |
| 2 | [02-rodape-icones-acoes](02-rodape-icones-acoes.md) | Ícones de plugins no rodapé à esquerda de Configurações (ação direta ou menu) | Fase 1 |
| 3 | [03-painel-lateral-dock-overlay](03-painel-lateral-dock-overlay.md) | Painel lateral `DOCKED`/`OVERLAY`, colapsável, redimensionável e persistido no `ui-core` | Fases 1 e 2 |
| 4 | [04-exemplo-docs-validacao](04-exemplo-docs-validacao.md) | Exemplo/fixture, documentação para autores de plugin e regressão completa | Fases 1–3 |

## Fluxo final

`@Extension FooterAction (ícone no rodapé) → AppController → toggleSidePanel/abrir painel →`
`SidePanelContributor (DOCKED ou OVERLAY) → ControllerContent (OnInit/OnChange/OnHide/OnDispose) →`
`JPanelApp (JSplitPane ou camada overlay, colapsável, largura/estado persistidos)`.

Tela central continua: `@Extension ItemMenu/ControllerPlugin → AppController.showContent → JPanelApp contentPanel`.

## Critério de conclusão do projeto

1. Um plugin pode adicionar um ícone no rodapé à esquerda de Configurações,
   executando ação direta ou abrindo menu, e o ícone some ao remover/atualizar o
   plugin.
2. Um plugin pode declarar um painel lateral em modo `DOCKED` (encolhe o
   conteúdo central) ou `OVERLAY` (flutua sobre o conteúdo sem redimensioná-lo).
3. O painel lateral é redimensionável por arraste e colapsável (recolhe para
   faixa/ícone), com estado persistido por painel e restaurado ao reabrir o app.
4. Múltiplos contribuidores convivem (abas/seleção no dock; um overlay por vez),
   com descarte e limpeza ao remover o plugin sem vazar classloader.
5. A escolha entre tela central (área toda do conteúdo) e painel lateral é do
   desenvolvedor do plugin (contratos distintos), sem quebrar nenhuma tela atual.
6. Suíte completa verde e roteiro manual aprovado com plugin de exemplo.
