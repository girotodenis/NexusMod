# Estado — plugin de IA que gera e instala plugins via chat

Atualize este arquivo ao final de cada fase executada em sessão separada.
Legenda: `[ ]` pendente · `[~]` em andamento · `[x]` concluído.

## Quadro de fases

| Fase | Arquivo | Status | Data | Resumo / observações |
| --- | --- | --- | --- | --- |
| 1 | [01-workspace-scaffold-build](01-workspace-scaffold-build.md) | [x] | 2026-12-15 | Workspace em staging, template Maven/PF4J, build com timeout e validação; testes verdes |
| 2 | [02-contratos-chat-ferramentas](02-contratos-chat-ferramentas.md) | [ ] | — | — |
| 3 | [03-painel-chat-ui](03-painel-chat-ui.md) | [ ] | — | — |
| 4 | [04-harness-testes-plugin](04-harness-testes-plugin.md) | [ ] | — | — |
| 5 | [05-plugin-chat-basico](05-plugin-chat-basico.md) | [ ] | — | — |
| 6 | [06-ferramentas-geracao-instalacao](06-ferramentas-geracao-instalacao.md) | [ ] | — | — |
| 7 | [07-seguranca-auditoria](07-seguranca-auditoria.md) | [ ] | — | — |

## Handoff atual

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
- **Próxima fase sugerida:** Fase 02 (contratos de chat e ferramentas), sem
  dependência de fase; Fase 03 depende da Fase 02.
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
  `PluginWorkspaceService` e `AppInfo.VERSION`.
- **Ordem/dependências:** 2 → 3; 1 + 4 + 5 → 6; 5 + 6 → 7. Fases 1 e 4 usam
  apenas os pré-requisitos da base.

## Histórico de sessões

| Data | Fase | Resumo |
| --- | --- | --- |
| 2026-12-15 | 01 | Workspace, template e build em `pf4j-common`/`osgi`; `CoreResourses`/`Main`; 6 testes novos em `DefaultPluginWorkspaceServiceTest` + caso em `PluginArtifactValidatorTest`; suíte verde e package OK. Próxima: Fase 02. |
