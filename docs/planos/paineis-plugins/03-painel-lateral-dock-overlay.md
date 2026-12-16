# Fase 03 — Painel lateral: dock, overlay e colapso no `ui-core`

## Objetivo
Implementar o painel lateral à direita da tela principal hospedando
`SidePanelContributor`, com dois modos escolhidos pelo plugin (`DOCKED` encolhe
o conteúdo central; `OVERLAY` flutua sobre o conteúdo sem redimensioná-lo),
redimensionamento por arraste, colapso para faixa/ícone, persistência e limpeza
por plugin.

## Depende de
- Fases 01 e 02.

## Entrega

Em `osgi` (`Main`):
- Registrar `SidePanelContributor.class` como os demais extension points
  (`PluginContext`), adicionando ao `AppController`; remoção em
  uninstall/update hooks.

Em `ui-core`:
- `JPanelApp`:
  - **DOCKED** (`JSplitPane` entre conteúdo central e painel): abrir reduz a
    largura do conteúdo central; divisória arrastável; largura limitada por
    `minWidth`/`maxWidth` (default de `maxWidth`: 50% da janela); fechar devolve
    o espaço e restaura o layout anterior.
  - **OVERLAY**: painel ancorado à direita desenhado **por cima** do conteúdo
    central (camada superior/`JLayeredPane`), sem alterar o tamanho do conteúdo;
    borda/sombra discreta; no máximo um overlay ativo; fechar/cancelar retira a
    camada.
  - **Cabeçalho do painel**: ícone (se houver), título, botão de fechar e, se
    `collapsible()` verdadeiro, botão de recolher/expandir.
  - **Colapso**: recolhido = faixa estreita (~36px) na borda com o ícone/tooltip
    do painel, clicável para expandir; `startCollapsed()` define o estado
    inicial; se `collapsible()` falso, só há fechar (sem faixa).
  - **Múltiplos contribuidores** no modo `DOCKED`: abas/seletor no topo do dock
    quando houver mais de um, preservando o painel ativo; `order()` define a
    ordem; no `OVERLAY`, abrir outro painel substitui o overlay atual.
  - layout, repaint e tema (FlatLaf) consistentes; nada muda no `contentPanel`
    quando o dock está fechado.
- `AppController`:
  - registro/remoção de `SidePanelContributor` por `pluginId`;
  - `openSidePanel(id)`, `closeSidePanel()`, `toggleSidePanel(id)`,
    `collapseSidePanel()`, `expandSidePanel()`, `isSidePanelOpen()`,
    `isSidePanelCollapsed()` (implementando `ControllerRoot`);
  - lifecycle: `OnInit`/`OnChange` ao abrir, `OnHide` ao fechar/colapsar,
    `OnDispose` ao remover o plugin, trocar de plugin atualizado ou fechar a
    janela;
  - persistência em `SettingsService` por painel:
    `system.sidePanel.<id>.open`, `system.sidePanel.<id>.width`,
    `system.sidePanel.<id>.collapsed`, `system.sidePanel.active`; restauração no
    início apenas se o contribuidor existir;
  - `removeMenuByPlugin(pluginId)` remove painel e contribuidor; limpeza ao
    atualizar/desinstalar plugin (hooks existentes);
  - telas centrais (`showContent`, configurações, notificações, progresso)
    continuam iguais com o painel aberto.

## Fora de escopo
- Conteúdo do assistente/chat ou de qualquer plugin específico (Fase 04).
- Múltiplos docks simultâneos ou painéis flutuantes livres (arrastar janela).

## Áreas previstas
`osgi/src/main/java/com/dsg/nexusmod/Main.java`,
`ui-core/src/main/java/com/dsg/ui/JPanelApp.java`,
`ui-core/src/main/java/com/dsg/ui/AppController.java`,
`ui-core/src/main/java/com/dsg/ui/settings/AppearanceSettings.java`,
testes em `ui-core/src/test/java`.

## Plano de execução
1. Implementar hospedagem e hierarquia do painel em `JPanelApp` (docked +
   overlay + cabeçalho + colapso + abas).
2. Integrar no `AppController` (registro, lifecycle, persistência, limpeza por
   plugin) e `Main`.
3. Testes headless: modos, colapso/expansão, largura, persistência, abas,
   lifecycle, remoção de plugin; regressão das telas atuais.

## Critérios de aceite
- Plugin em `DOCKED`: abrir encolhe o conteúdo central; arrastar a divisória
  respeita min/max; fechar restaura exatamente o layout anterior.
- Plugin em `OVERLAY`: abrir não altera bounds do conteúdo central; painel fica
  visível sobre o conteúdo e fecha sem resíduo.
- `collapsible`: recolher reduz o painel à faixa/ícone; clicar expande; estado e
  largura persistem entre sessões.
- Remover o plugin descarta controller/painel, remove abas/overlay e faixa, sem
  exceções nem vazamento.
- Múltiplos contribuidores funcionam com abas/seleção; nenhuma regressão em
  `app.loadMenu`, `app.openSettings`, notificações, progresso e menus.

## Testes obrigatórios
- `ui-core`: `DOCKED` encolhe/restaura conteúdo; `OVERLAY` não redimensiona
  conteúdo; colapso/expansão; limites de largura; persistência de
  open/width/collapsed/active; dois contribuidores com abas; `OnInit`/`OnHide`/
  `OnDispose` chamados; remoção por pluginId; overlay substituído ao abrir outro.
- Regressão: `JPanelAppTest`, `GlobalSettingsControllerTest`, `AppController` e
  suíte atual de `ui-core`.
- Validação:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

## Guardrails
- UI exclusivamente na EDT; nada de bloquear a EDT ao abrir painel.
- `ControllerRoot` só recebeu métodos `default` na Fase 01; não alterar
  assinaturas existentes.
- Atualizar `ESTADO.md` e parar.
