# Fase 01 — Contratos de extensão de UI (rodapé e painel lateral)

## Objetivo
Definir de forma aditiva os contratos de UI que permitem a plugins contribuir
ícones/ações no rodapé e painéis na lateral direita, com escolha de modo
(`DOCKED`/`OVERLAY`) e opção de colapso, sem alterar os contratos atuais.

## Depende de
- Nenhuma fase anterior do plano.

## Entrega

Em `pf4j-common` (`com.dsg.nexusmod.ui`):
- **Rodapé**:
  - `FooterAction extends ExtensionPoint`: `String id()`, `String tooltip()`,
    `Icon icon()`, `int order()` (default `100`),
    `default void onAction(ControllerRoot root) {}`,
    `default List<FooterMenuItem> menuItems() { return List.of(); }`,
    `default boolean active() { return false; }` (realce opcional do ícone).
  - `FooterMenuItem` (imutável): `text`, `icon` (opcional), `enabled` (default
    `true`), `action` (`Consumer<ControllerRoot>`), `FooterMenuItem.separator()`.
- **Painel lateral**:
  - `SidePanelMode` (enum): `DOCKED`, `OVERLAY`.
  - `SidePanelContributor extends ExtensionPoint`:
    - `String id()`;
    - `String title()`;
    - `Icon icon()` (opcional);
    - `default SidePanelMode mode() { return SidePanelMode.DOCKED; }`;
    - `default int preferredWidth() { return 380; }`;
    - `default int minWidth() { return 280; }`;
    - `default int maxWidth() { return 0; }` (`0` = limite seguro, ex.: 50% da
      janela);
    - `default boolean collapsible() { return true; }`;
    - `default boolean startCollapsed() { return false; }`;
    - `default int order() { return 100; }`;
    - `ControllerContent<? extends JPanel> createController()` (reaproveita
      `OnInit`/`OnChange`/`OnHide`/`OnDispose`).
- `ControllerRoot`: métodos aditivos com `default` no-op:
  - `default void refreshFooterActions() {}`
  - `default void openSidePanel(String id) {}`
  - `default void closeSidePanel() {}`
  - `default void toggleSidePanel(String id) {}`
  - `default void collapseSidePanel() {}`
  - `default void expandSidePanel() {}`
  - `default boolean isSidePanelOpen() { return false; }`
  - `default boolean isSidePanelCollapsed() { return false; }`

## Fora de escopo
- Implementação visual no rodapé ou no dock (Fases 02 e 03).
- Qualquer contrato de IA/chat/assistente.
- Alterar `ItemMenu`, `ControllerPlugin`, `ControllerContent` ou `SettingsContributor`.

## Áreas previstas
`pf4j-common/src/main/java/com/dsg/nexusmod/ui/`,
`pf4j-common/src/main/java/com/dsg/nexusmod/controller/ControllerRoot.java`,
testes em `pf4j-common/src/test/java`.

## Plano de execução
1. Criar enums/contratos e records em `com.dsg.nexusmod.ui`.
2. Adicionar métodos `default` no `ControllerRoot`.
3. Testes de compilação/defaults e verificação de compatibilidade com
   implementações fake existentes.

## Critérios de aceite
- Todos os contratos são aditivos; implementações fake de `ControllerRoot`/plugins
  continuam compilando.
- Defaults documentados: `DOCKED`, largura 380, colapsável, sem estado inicial
  colapsado.
- Nenhum código Swing/UI concreto nesta fase.

## Testes obrigatórios
- `pf4j-common`: defaults dos métodos de `SidePanelContributor`/`FooterAction`,
  `FooterMenuItem.separator()` e compilação dos contratos.
- Validação:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

## Guardrails
- Só `pf4j-common`; não implementar layout nem wiring no `osgi`/`ui-core`.
- Atualizar `ESTADO.md` e parar.
