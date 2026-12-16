# Estado — plugin de IA que gera e instala plugins via chat

Atualize este arquivo ao final de cada fase executada em sessão separada.
Legenda: `[ ]` pendente · `[~]` em andamento · `[x]` concluído.

## Quadro de fases

| Fase | Arquivo | Status | Data | Resumo / observações |
| --- | --- | --- | --- | --- |
| 1 | [01-workspace-scaffold-build](01-workspace-scaffold-build.md) | [x] | 2026-12-15 | Workspace em staging, template Maven/PF4J, build com timeout e validação; testes verdes |
| 2 | [02-contratos-chat-ferramentas](02-contratos-chat-ferramentas.md) | [x] | 2026-12-15 | Contratos neutros de chat, streaming/cancelamento, ferramentas, registry e aprovação em `pf4j-common`; testes verdes |
| 3 | [03-painel-chat-ui](03-painel-chat-ui.md) | [x] | 2026-12-15 | `ChatPanel`/`ChatController` no `ui-core`: streaming, cancelamento, markdown/código, cartões de ferramenta, aprovação dialogada e centralização na EDT; testes headless verdes e demo manual OK |
| 4 | [04-harness-testes-plugin](04-harness-testes-plugin.md) | [x] | 2026-12-15 | `PluginManagementService` coordenado (lock/watcher/UI/paths) e harness `PluginTestService`/`PluginSelfTest` com passos, timeout, logs e cleanup; testes verdes |
| 5 | [05-plugin-chat-basico](05-plugin-chat-basico.md) | [ ] | — | — |
| 6 | [06-ferramentas-geracao-instalacao](06-ferramentas-geracao-instalacao.md) | [ ] | — | — |
| 7 | [07-seguranca-auditoria](07-seguranca-auditoria.md) | [ ] | — | — |

## Handoff atual

- **Fase 04 concluída (2026-12-15):**
  - `pf4j-common` (`com.dsg.nexusmod.osgi`): novos contratos aditivos
    `PluginManagementService` (`inspect`, `install`, `uninstall`,
    `findInstalledJar`), `PluginTestService` (`testJar`/`testInstalled` com
    overload de timeout), `PluginTestReport` (sucesso, plugin/versão/JAR,
    `installedByTest`, passos, logs, duração e resumo), `PluginTestStep` +
    `PluginTestStepStatus` (`PASSED`/`FAILED`/`SKIPPED`/`TIMED_OUT`, com
    constantes de passos `INSPECT`/`INSTALL`/`START`/`SELF_TEST`/`CLEANUP`/
    `LOGS`) e extension point `PluginSelfTest` (`name`, `timeout`, `run`) com
    `PluginSelfTestContext`/`PluginSelfTestResult`.
  - `CoreResourses`: construtor aditivo e getters opcionais
    `getPluginManagementService()`/`getPluginTestService()` (construtores
    existentes preservados). `OSGiFramework.getExtensions(Class, pluginId)` é
    método default; `OsgiCore` delega e `Pf4jOSGiAdapter` retorna as instâncias
    carregadas das extensions registradas (com fallback para o
    `PluginManager`). `SettingsService.unregister(SettingsContributor)` e
    `ThemeRegistry.unregister(ThemeContributor)` aditivos; `SqliteSettingsService`
    e `DefaultThemeRegistry` implementam a remoção.
  - `osgi` (`com.dsg.nexusmod.updates.DefaultPluginManagementService`):
    encapsula `PluginInstallService`, compartilha a mesma `PluginOperationLock`
    do `Main`/`PluginLoader`/`PluginInstaller`, valida com
    `PluginArtifactValidator.validatePluginJar` + `inspect`, publica/remove JARs
    atomicamente em `pluginsDir` com `PluginUpdatePaths`/`sanitizePluginId`,
    preserva JAR anterior em falha, sincroniza `PluginWatcherSync` e
    `PluginUiHooks` (antes/depois), remove JARs antigos/órfãos e limpa
    contribuições de menu/controller via hooks e de settings/tema via
    extension points/unregister. Também remove contribuições de plugins
    substituídos e restaura o estado anterior em rollback.
  - `osgi` (`com.dsg.nexusmod.test.DefaultPluginTestService` + captura de logs):
    executa apenas sob demanda, sob lease de escrita do lock compartilhado
    durante toda a operação; passos `INSPECT` (validator + inspect), `INSTALL`
    (publicação/instalação/restauração), `START` (estado `STARTED` e
    contribuições/self-tests), `SELF_TEST` (cada extension com executor virtual
    e timeout, sucesso/falha/exceção/timeout), `CLEANUP` (remove instância
    temporária/restaura plugin anterior e verifica preservação) e `LOGS`
    (captura Logback limitada a ~16 KB via `PluginLogCapture`). Plugin já
    instalado é apenas verificado e não é desinstalado ao final.
  - `Main`: cria `PluginLoader` antes do registro dos extension points e injeta
    o mesmo `PLUGIN_OPERATION_LOCK`, `PluginUpdatePaths`, `PluginArtifactValidator`
    e `PluginUiHooks` no management, no teste e no serviço de atualização;
    `CoreResourses` entregue aos plugins expõe os novos serviços. Nenhuma
    execução automática no bootstrap; sem chat/LLM/UI novos.
  - Testes: `DefaultPluginTestServiceTest` (11: jar válido com self-tests/logs/
    cleanup de menus/controllers/settings/tema, jar sem self-test, descritor
    inválido, dependência ausente, falha de start, self-test falho, self-test
    timeout, preservação de plugin anterior em falha, restauração após teste
    bem-sucedido, plugin já instalado preservado e bloqueio durante lease de
    escrita do updater), `DefaultPluginManagementServiceTest` (3: publicação/
    remoção com watcher/hooks, rollback com contribuições, inspeção combinada)
    e caso aditivo em `CoreResoursesChatTest` — 4 testes novos em
    `pf4j-common`. Fixtures em `osgi/src/test/java/com/dsg/nexusmod/test/fixture`
    e `PluginJarFixture` ampliado com `writePluginJar`.
  - Repositório alterado: NexusMod (base). Commit local (sem push): `49ba2f3`
    — Fase 04 (código, testes e fixtures); este handoff em
    `docs/planos/ESTADO.md` é commit separado.
  - Validação: `mvn -B -pl pf4j-common,osgi,ui-core -am test` — 41 testes em
    `pf4j-common`, 57 em `ui-core` e 148 em `osgi`, todos verdes;
    `mvn -B -DskipTests package` — BUILD SUCCESS.
  - Fora de escopo mantido: sem chat/LLM/gerador de código, sem UI nova e sem
    execução automática no startup; nenhum arquivo em `plugin-backups`/
    `plugin-cache` do updater foi alterado pelo harness.
- **Fase 03 concluída (2026-12-15):**
  - `ui-core` (`com.dsg.ui.chat`): componente reutilizável sem registro de menu
    nem alteração de telas existentes.
  - `ChatController`: estado/histórico separado da view, com `ChatProvider`,
    `ChatToolRegistry` e `ToolApprovalHandler` injetados (sem singletons);
    `send`/`cancel`/`close`, loop de ferramentas com limite
    (`DEFAULT_MAX_TOOL_ROUNDS = 4`), histórico consistente em cancelamento,
    erros tipados (`ChatEntry.Error`), trabalho do provider/ferramentas fora da
    EDT e publicação de snapshots imutáveis (`ChatViewState`) pelo dispatcher
    de UI (padrão `SwingUtilities.invokeLater`); executor daemon próprio
    encerrado no `close`, listeners removidos e cancelamento cooperativo/
    interrupção do worker.
  - `ChatPanel`: painel Swing/FlatLaf com área de mensagens, campo de entrada
    (Enter envia, Shift+Enter quebra linha), botões Enviar/Cancelar, indicador
    de streaming; renderização simples de markdown/código via
    `ChatMarkdownRenderer` (fences ```lang, código inline, negrito,
    cabeçalhos, quebras e escape HTML); cartões de ferramenta
    (`WAITING_APPROVAL`, `RUNNING`, `SUCCESS`, `FAILURE`) e de erro;
    `close()`/`dispose()`/`removeNotify()` removem listener e encerram o
    controlador; callbacks garantidos na EDT.
  - Aprovação: `ApprovalDialogHandler` (diálogo modal na EDT, chamável de
    thread de trabalho; nega por segurança em ambiente headless) implementa o
    `ToolApprovalHandler` injetado no controlador/painel.
  - Modelos/contratos de UI: `ChatEntry` selado (`Message`, `ToolCard`,
    `Error`), `ChatViewState` (snapshot com `canSend`/`canCancel`/`busy`),
    `ChatViewListener`, `ToolCardStatus`.
  - Demo manual isolado: `ui-core/src/test/java/com/dsg/ui/chat/ChatPanelManualDemo.java`
    (provider falso com streaming e ferramenta `demo_status` que exige
    aprovação), sem alterar menus/telas.
  - Testes (headless): `ChatControllerTest` (9: streaming na EDT e entrada
    liberada, cancelamento com histórico consistente, erro do provider, evento
    `Failed`, aprovação negada sem executar ferramenta, ferramenta permitida
    com cartão de sucesso, `close` cancelando/encerrando executor/limpando
    listeners, executor padrão sem thread vazando, provider nulo),
    `ChatMarkdownRendererTest` (5) e `ChatPanelTest` (2: ciclo de vida e
    renderização markdown) — 16 testes novos, 57 no `ui-core`.
  - Repositório alterado: NexusMod (base). Commit local (sem push):
    `57984d1` — Fase 03 (código, testes e demo); este handoff em
    `docs/planos/ESTADO.md` é commit separado.
  - Validação: `mvn -B -pl pf4j-common,osgi,ui-core -am test` — 40 testes em
    `pf4j-common`, 57 em `ui-core` e 134 em `osgi`, todos verdes;
    `mvn -B -DskipTests package` — BUILD SUCCESS.
  - Roteiro manual: com display disponível, executar `ChatPanelManualDemo`
    (IDE ou classpath de teste do `ui-core`); enviar mensagem comum (streaming
    e markdown/código), mensagem contendo “ferramenta” e testar Permitir,
    Negar e Cancelar no diálogo; conferir cartões, liberação da entrada e
    fechamento da janela sem exceções/threads remanescentes. Smoke local com
    `DISPLAY=:1` abriu a janela sem erros (execução encerrada por timeout).
  - Fora de escopo mantido: sem plugin de IA, sem menu/tela global, sem
    provider real/HTTP, sem ferramentas de workspace/build/instalação.
- **Fase 02 concluída (2026-12-15):**
  - `pf4j-common` (`com.dsg.nexusmod.chat`): contratos neutros de conversa e
    streaming — `ChatRole` (`SYSTEM`, `USER`, `ASSISTANT`, `TOOL`),
    `ChatMessage` (com `toolCallId` opcional e factories), `ChatHistory`
    (thread-safe, snapshot imutável), `ChatCancellation`,
    `ChatStreamEvent` selado (`TextDelta`, `ToolCallEvent`, `Completed`,
    `Failed`), `ChatStreamListener`, `ChatRequest` (mensagens + specs de
    ferramentas), `ChatResponse` (conteúdo + `ToolCall`), `ChatProvider`
    (envio com streaming e cancelamento), `ChatError`/`ChatErrorCode` e
    `ChatProviderException`.
  - Ferramentas: `ChatTool` como extension point PF4J (`name`, `description`,
    `schema`, `requiresApproval`, `timeout`, `execute` com
    `ToolExecutionContext`); `ChatToolSpec`, `ToolSchema`/`ToolParameter`
    (validação de obrigatórios e tipos), `ToolCall`, `ToolResult`/
    `ToolResultStatus`/`ToolErrorCode` tipados (sucesso, erro, timeout,
    cancelado, rejeitado, saída truncada e duração).
  - `ChatToolRegistry`: registro único por nome (rejeita duplicidade/nome
    inválido), busca/specs, despacho fora da thread chamadora em executor
    daemon de uso único com timeout e cancelamento cooperativo; valida
    argumentos, consulta aprovação opcional (nega por padrão se obrigatória e
    ausente), trunca saída acima do limite e converte exceção/resultado nulo em
    `ToolResult` estruturado.
  - Aprovação: `ToolApprovalHandler`, `ToolApprovalRequest` e
    `ToolApprovalDecision` (`ALLOW`/`DENY`/`CANCEL`), documentado que a
    decisão de UI ocorre na EDT e a execução da ferramenta fora dela.
  - `CoreResourses`: construtores e getters opcionais aditivos
    `getChatToolRegistry()`, `getChatProvider()` e
    `getToolApprovalHandler()`; construtores existentes preservados.
  - Testes: `ChatProviderTest` (4: streaming/histórico, cancelamento, erro
    tipado e evento de tool call), `ChatToolRegistryTest` (15: registro/
    duplicidade, execução fora da thread, argumentos inválidos, não encontrada,
    exceção, timeout, truncamento, cancelamento antes/durante, aprovação
    permitida/negada/cancelada/ausente, resultado nulo e schema) e
    `CoreResoursesChatTest` (2: compatibilidade dos construtores e getters de
    chat).
  - Repositório alterado: NexusMod (base). Commit local (sem push):
    `f7972b0` — Fase 02 (contratos, testes e `CoreResourses`); este handoff em
    `docs/planos/ESTADO.md` é commit separado.
  - Validação: `mvn -B -pl pf4j-common,osgi,ui-core -am test` — 40 testes em
    `pf4j-common`, 41 em `ui-core` e 134 em `osgi`, todos verdes;
    `mvn -B -DskipTests package` — BUILD SUCCESS.
  - Fora de escopo mantido: sem provedor HTTP/OpenAI, UI Swing ou ferramentas
    concretas; `pf4j-common` sem dependências de UI, HTTP ou cliente LLM.
- **Fase 01 concluída (2026-12-15):**
  - `pf4j-common` (`com.dsg.nexusmod.osgi`): interface
    `PluginWorkspaceService` (`createWorkspace`, `openWorkspace`, `writeFile`,
    `readFile`, `listFiles`, `applyTemplate`, `build` com timeout opcional);
    record `PluginBuildResult` (`success`, `jarPath`, `exitCode`, `output`,
    `errorCode`, `message`); enum `PluginBuildErrorCode`; `CoreResourses`
    ganhou construtor aditivo com `PluginWorkspaceService` e getter
    `getPluginWorkspaceService()` tolerante a `null` (construtores existentes
    preservados).
  - `osgi` (`com.dsg.nexusmod.workspace`):
    `DefaultPluginWorkspaceService` cria/abre workspace em
    `HostEnvironment.getStagingDir()` com id sanitizado por
    `PluginUpdatePaths.sanitizePluginId`, valida caminhos relativos (rejeita
    absoluto, `..` e symlink para fora), aplica template Maven/PF4J com
    `plugin.properties` SemVer e `PluginActivator extends org.pf4j.Plugin`,
    executa build configurável (`PluginBuildRunner`/`PluginBuildExecution`,
    padrão `ProcessPluginBuildRunner` com `mvn -B -o -DskipTests package`,
    timeout padrão 120 s, saída combinada limitada), localiza o JAR em
    `target/` e valida com `PluginArtifactValidator.validatePluginJar` +
    `PluginVersion` e `PluginInstallService.inspect`; nada é instalado.
  - `PluginArtifactValidator` ganhou `validatePluginJar(Path)` para validação
    estrutural local (descritor, SemVer, `plugin.class` no JAR e
    `plugin.homepage` HTTPS opcional), reutilizada pelo workspace; `Main` cria
    o serviço e o injeta no `CoreResourses` dos plugins.
  - Testes: `DefaultPluginWorkspaceServiceTest` (6 testes: scaffold,
    leitura/escrita, sanitização/symlink, build sucesso/falha/timeout/tool
    ausente, JAR inválido/inspeção e integração opcional com Maven offline) e
    novo caso em `PluginArtifactValidatorTest`.
  - Repositório alterado: NexusMod (base). Commits locais (sem push):
    `3abb4d1` (fase, código e testes) e o commit deste handoff em
    `docs/planos/ESTADO.md`.
  - Validação: `mvn -B -pl pf4j-common,osgi,ui-core -am test` — 19 testes em
    `pf4j-common`, 41 em `ui-core` e 134 em `osgi`, todos verdes;
    `mvn -B -DskipTests package` — BUILD SUCCESS.
- **Próxima fase sugerida:** Fase 05 (módulo `plugin-chat` com chat e
  provider; depende das Fases 02 e 03, concluídas). Fase 04 já concluída e a
  Fase 06 fica condicionada às Fases 01, 04 e 05.
- **Repositórios:** base no NexusMod
  (`/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod`); plugin no
  `plugin-chat` (`/home/dsgiroto/Projetos/aiterminal/projetos/plugin-chat`,
  git `https://github.com/girotodenis/plugin-chat.git`). Fases 1–4 alteram a
  base; 5–6 alteram o plugin-chat; 7 altera base e/ou plugin-chat.
- **Commits:** commit local ao final de cada fase no(s) repositório(s)
  alterado(s); **não fazer push** (responsabilidade do humano).
- **Escopo local:** plugins criados pelo `plugin-chat` são locais (instalados
  em `pluginsDir`); não são publicados em catálogo online/updater nem em
  repositório/release remoto.
- **Pré-requisitos já disponíveis na base:** `PluginInstallService`,
  `HostEnvironment`, `CoreResourses` com os novos getters, `PluginOperationLock`,
  `PluginWatcherSync`, `PluginUiHooks`, `PluginUpdatePaths`,
  `PluginBackupStore`, `PluginArtifactValidator`, `PluginVersion`,
  `PluginWorkspaceService`, `PluginManagementService`, `PluginTestService`,
  `PluginSelfTest` e `AppInfo.VERSION`.
- **Ordem/dependências:** 2 → 3; 1 + 4 + 5 → 6; 5 + 6 → 7. Fases 1 e 4 usam
  apenas os pré-requisitos da base.

## Histórico de sessões

| Data | Fase | Resumo |
| --- | --- | --- |
| 2026-12-15 | 01 | Workspace, template e build em `pf4j-common`/`osgi`; `CoreResourses`/`Main`; 6 testes novos em `DefaultPluginWorkspaceServiceTest` + caso em `PluginArtifactValidatorTest`; suíte verde e package OK. Próxima: Fase 02. |
| 2026-12-15 | 02 | Contratos de chat/streaming/cancelamento, `ChatTool` (extension point), `ToolCall`/`ToolResult` tipados, `ChatToolRegistry` (nome único, validação, timeout, truncamento) e aprovação em `pf4j-common`; getters opcionais em `CoreResourses`; 21 testes novos (40/41/134 verdes) e package OK. Commit local `f7972b0`. Próxima: Fase 03 e/ou Fase 04. |
| 2026-12-15 | 03 | `ChatController`/`ChatPanel`/`ChatMarkdownRenderer`/`ApprovalDialogHandler` e modelos `ChatEntry`/`ChatViewState` em `ui-core` (`com.dsg.ui.chat`); streaming/cancelamento/erro/aprovação negada, cartões de ferramenta, EDT e cleanup no fechamento; 16 testes novos (40/57/134 verdes), package OK e demo manual isolado validado. Commit local `57984d1`. Próxima: Fase 04 e/ou Fase 05. |
| 2026-12-15 | 04 | `PluginManagementService` coordenado (lock/watcher/UI/paths/rollback) e harness `PluginTestService`/`PluginTestReport`/`PluginSelfTest` com passos inspect/install/start/self-test/logs/cleanup, timeout, captura de logs e limpeza de menus/controllers/settings/tema; 15 testes novos (41/57/148 verdes), package OK. Commit local `49ba2f3`. Próxima: Fase 05. |
