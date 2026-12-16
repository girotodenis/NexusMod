# Fase 02 — Rodapé com ícones e menus contribuídos por plugins

## Objetivo
Permitir que plugins adicionem ícones no rodapé à esquerda do ícone de
Configurações globais, executando uma ação direta ou abrindo um menu popup
definido pelo plugin, com remoção automática ao desinstalar/atualizar.

## Depende de
- Fase 01.

## Entrega

Em `osgi` (`Main`):
- Registrar `FooterAction.class` no `osgiCore.registerPlugin(...)` como
  `ItemMenu`, com `PluginContext.set/clear`, chamando
  `app.addFooterAction((FooterAction) extensionPoint)`.

Em `ui-core`:
- `AppController`: `addFooterAction(FooterAction)`, `removeFooterAction(id)`,
  `removeFooterActionsByPlugin(pluginId)` (também chamado por
  `removeMenuByPlugin`/hooks de update/remoção), `refreshFooterActions()`,
  implementação do `ControllerRoot.refreshFooterActions()`; associa `pluginId`
  via `PluginContext` (fallback: parâmetro do plugin).
- `JPanelApp`:
  - rodapé ganha container de ações de plugins **entre Logs e Configurações**
    (`[mensagem] [Versão] [Logs] [ícones de plugins] [⚙]`);
  - renderização por `order()` (esquerda→direita), ícone 16px com tooltip,
    cursor de mão, sem texto;
  - clique: se `menuItems()` (recalculado na abertura) não vazio →
    `JPopupMenu` ancorado no ícone (itens com texto/ícone/enabled/separadores);
    senão → `onAction(root)`; tudo na EDT;
  - realce sutil quando `active()` for verdadeiro; `refreshFooterActions()`
    re-renderiza os ícones;
  - `removeFooterAction` fecha popup aberto e descarta o componente;
  - ícones atuais (Versão, Logs, ⚙) intactos.

## Fora de escopo
- Painel lateral/dock/overlay e `SidePanelContributor` (Fase 03).
- Alterar o `plugin-chat` ou qualquer plugin existente.

## Áreas previstas
`osgi/src/main/java/com/dsg/nexusmod/Main.java`,
`ui-core/src/main/java/com/dsg/ui/JPanelApp.java`,
`ui-core/src/main/java/com/dsg/ui/AppController.java`,
testes em `ui-core/src/test/java/com/dsg/ui/`.

## Plano de execução
1. Implementar container/ordem/clique/menu/realce no `JPanelApp`.
2. Wiring em `AppController` e `Main`; limpeza em `removeMenuByPlugin`.
3. Testes headless (ordem, clique, menu com itens habilitados/desabilitados/
   separadores, remoção, refresh).

## Critérios de aceite
- Plugin que declara `@Extension FooterAction` aparece no rodapé à esquerda de
  Configurações, na ordem de `order()`.
- Clique sem menu executa `onAction`; clique com menu abre popup com os itens
  atuais e fecha corretamente.
- Remover o plugin remove o ícone e fecha popup aberto; atualizar o plugin troca
  o ícone sem duplicar.
- Plugins existentes (menu lateral) e funcionalidades de Versão/Logs/
  Configurações não mudam.

## Testes obrigatórios
- `ui-core`: ícone renderizado na posição esperada; ordenação; ação direta;
  menu com separador/item desabilitado; refresh após mudança de estado; remoção
  por pluginId; popup fechado ao remover.
- Regressão: suíte atual de `ui-core` (menu, settings, chat).
- Validação:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

## Guardrails
- Toda interação com Swing na EDT; `onAction`/itens de menu executam na EDT
  (ações demoradas devem delegar para worker do próprio plugin).
- Não mover nem redimensionar os ícones nativos do rodapé.
- Atualizar `ESTADO.md` e parar.
