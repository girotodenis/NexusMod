# Fase 06 — UI: URL do catálogo, verificação, badge e atualização

## Objetivo
Expor a atualização online no painel **Configurações → Plugins**: editar a URL
do catálogo XML, verificar atualizações, marcar plugins desatualizados e
executar download/instalação com confirmação e progresso, sem travar a EDT.

## Depende de
- Fase 05 (`PluginUpdateService` injetado no `GlobalSettingsController`).

## Entrega
Em `ui-core`:

- `PluginUpdateUiModel` (classe pura testável em
  `com.dsg.ui.settings`): dada `PluginUpdateStatus` + estado de operação
  (`checking`, `updating`, `rollbacking`), calcula textos/estados:
  - badge: `Nova versão <version> disponível` quando `updateAvailable`;
  - texto/estado do botão Atualizar (habilitado somente com atualização,
    desabilitado durante verificação/operação);
  - versão atual/última e erro quando houver.
- `GlobalSettingsController`:
  - no topo do `PluginsPanel`, além de "Instalar plugin..." e "Atualizar":
    - campo `JTextField` com a URL do catálogo (`service.getCatalogUrl()`);
    - botão **Salvar URL**: chama `service.setCatalogUrl(texto)`; em
      `IllegalArgumentException` mostra diálogo de erro e não altera o valor
      atual; em sucesso notifica "URL do catálogo salva. Verificando
      atualizações..." e atualiza o campo;
    - botão **Restaurar padrão**: grava `service.defaultCatalogUrl()` via
      `setCatalogUrl`;
    - botão **Verificar atualizações**: desabilita e muda texto para
      "Verificando..." durante `checkForUpdates(true)`; ao concluir (via
      `whenComplete` + `SwingUtilities.invokeLater`) restaura botão, mostra
      notificação com quantidade de atualizações encontradas ou diálogo de
      erro com a mensagem tipada, e atualiza a lista.
  - `PluginRow`:
    - exibe badge/label de nova versão usando `PluginUpdateUiModel`;
    - exibe origem do plugin (link/botão com `plugin.homepage` do DTO ou
      `release.pageUrl` quando houver; abrir via `Desktop.browse` com
      `isDesktopSupported` e tratamento de exceção);
    - botão **Atualizar**: habilitado conforme modelo; ao clicar pede
      confirmação (`JOptionPane`) avisando que o plugin será parado,
      atualizado e recarregado; em seguida desabilita ações da linha, abre
      diálogo de progresso (`JDialog` com `JProgressBar` indeterminada até o
      primeiro progresso e depois percentual) e chama
      `service.update(pluginId, progress -> SwingUtilities.invokeLater(...))`;
    - no sucesso (`whenComplete`): fecha diálogo, notifica "Plugin atualizado
      para X", atualiza a lista/modelo; no erro: fecha diálogo, mostra diálogo
      de erro + notificação e atualiza a lista.
  - Registro de listener de status:
    - criar `Consumer<PluginUpdateStatus>` no controller; adicionar em
      `onInit`/`onChage` apenas uma vez (guardar flag) e remover em
      `onHide`/`onDispose`;
    - callback do listener agenda refresh do painel na EDT com
      `SwingUtilities.invokeLater`, evitando recriar/duplicar listeners e
      mantendo o padrão de liberação de memória do projeto.
  - estado vazio/indisponível: se serviço for `null` (construtor antigo),
    painel funciona como hoje sem quebrar.
- Atualização de menus após update: garantida pelos `PluginUiHooks` do `Main`
  (Fase 05); a UI apenas atualiza a lista/estado.

## Fora de escopo
- Botões de rollback (Fase 07).
- Recuperação pós-crash, notificação global única por versão (Fase 08).

## Áreas previstas
`ui-core/src/main/java/com/dsg/ui/settings/GlobalSettingsController.java`,
`ui-core/src/main/java/com/dsg/ui/settings/PluginUpdateUiModel.java`,
`ui-core/pom.xml` (adicionar `junit-jupiter` test se ainda não existir),
testes em `ui-core/src/test/java/com/dsg/ui/settings/`.

## Plano de execução
1. Criar `PluginUpdateUiModel` e testes unitários.
2. Adicionar campo/botões de URL do catálogo e verificação no `PluginsPanel`.
3. Adicionar badge, origem, botão Atualizar, confirmação e diálogo de
   progresso.
4. Garantir ciclo de vida do listener em `onInit`/`onChage`/`onHide`/
   `onDispose`.
5. Validar roteiro manual com catálogo/JAR servidos localmente (ou GitHub
   Pages de teste).

## Critérios de aceite
- A URL exibida corresponde à configurada; salvar URL inválida (`http://`,
  texto vazio/malformado) mostra erro e mantém a anterior; URL válida persiste
  e dispara verificação.
- Botão Verificar não congela a janela e reflete estado "Verificando...".
- Plugin com versão menor que o catálogo exibe badge e botão Atualizar
  habilitado; plugin atualizado não exibe badge.
- Atualizar exibe confirmação e progresso, instala nova versão, fecha diálogo e
  atualiza a lista; falha mostra erro e mantém a versão anterior listada.
- Nenhuma exceção escapa de callback de listener; listener não fica registrado
  após sair da tela.

## Testes obrigatórios
- `PluginUpdateUiModelTest`: status com/sem atualização, badge, botão
  habilitado/desabilitado em checking/updating, erro, lista de rollback vazia.
- Teste de compilação/execução da suíte `ui-core`.
- Roteiro manual curto (registrar resultado no `ESTADO.md`):
  1. subir catálogo XML e JAR de fixture em servidor local HTTPS/HTTP via
     configuração de teste (ou usar GitHub Pages real);
  2. abrir Configurações → Plugins, validar URL exibida e alterar URL;
  3. verificar badge/botão; atualizar plugin ativo; confirmar menu recarregado
     e versão nova;
  4. simular URL inacessível e verificar diálogo de erro sem travar a UI.
- Ao final:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

## Guardrails
- Toda atualização Swing via `invokeLater`; nenhuma chamada de serviço na EDT
  que espere rede/arquivo.
- Não remover/alterar funcionalidades existentes do painel (instalar, ativar,
  desativar, remover).
- Preservar construtores existentes de `GlobalSettingsController`.
- Não implementar rollback nesta fase; atualizar `ESTADO.md` e parar.
