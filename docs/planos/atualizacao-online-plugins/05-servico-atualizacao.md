# Fase 05 — Serviço de verificação, atualização, rollback e agendamento

## Objetivo
Orquestrar o fluxo completo no core: verificar o catálogo, calcular status por
plugin, baixar/validar/instalar atualizações, executar rollback, agendar
verificações e expor o serviço para a UI e para o `Main`, mantendo o app
funcionando offline e sem travar a EDT.

## Depende de
- Fase 02 (`PluginUpdateSettings`, `PluginCatalogClient`, `PluginCatalog`).
- Fase 04 (`PluginInstaller`, `PluginBackupStore`, `PluginOperationLock`,
  `PluginWatcherSync`).

## Entrega
- Em `pf4j-common`, `com.dsg.nexusmod.osgi.AppInfo` com
  `public static final String VERSION` (SemVer do app, padrão `0.0.1`,
  sobrescrevível por `-Dapp.version`), usado para comparar `minAppVersion`.
- Em `osgi`, `com.dsg.nexusmod.updates.DefaultPluginUpdateService`:
  - implementa `PluginUpdateService` (Fase 01) recebendo por construtor:
    `OSGiFramework`, `SettingsService`, `PluginUpdatePaths`,
    `PluginUpdateSettings`, `PluginCatalogClient`, `PluginDownloader`,
    `PluginArtifactValidator`, `PluginInstaller`, `PluginBackupStore`,
    `ExecutorService` de trabalho e `ScheduledExecutorService` (injetáveis
    para teste; fábrica padrão usa threads virtuais `plugin-update-*`);
  - `getCatalogUrl`/`defaultCatalogUrl`/`setCatalogUrl`: `setCatalogUrl`
    valida via `PluginUpdateSettings` (inválido lança
    `IllegalArgumentException` sem persistir), limpa cache/status e agenda
    `checkForUpdates(false)`; `setCatalogUrl` não bloqueia a chamada;
  - `checkForUpdates(boolean manual)`:
    - single-flight (`AtomicReference<CompletableFuture<Void>>` ou lock);
      chamada concorrente reutiliza a mesma future;
    - executa em executor (nunca no chamador/EDT), chama
      `PluginCatalogClient.fetch()`, monta status para cada plugin de
      `osgiService.availablePlugins()` presentes no catálogo:
      `updateAvailable = PluginVersion.parse(release.version) > parse(installed)
      && parse(release.minAppVersion) <= parse(AppInfo.VERSION)`;
      `rollbackVersions` do `PluginBackupStore` excluindo a versão instalada;
      `canRollback = !rollbackVersions.isEmpty()`;
    - preserva último status em falha automática (registra log; futura falha
      só propaga em verificação manual); atualiza `lastCheckedAt` em sucesso;
    - publica em `ConcurrentHashMap<String, PluginUpdateStatus>` e notifica
      listeners (sem lock durante callback; exceção de listener não quebra a
      verificação);
  - `update(pluginId, progress)`:
    - rejeita se não houver atualização (`UPDATE_NOT_AVAILABLE`) ou se já
      houver operação em andamento para o plugin (`OPERATION_IN_PROGRESS`);
    - obtém `PluginRelease` do status, baixa via `PluginDownloader` (cache),
      valida via `PluginArtifactValidator`, chama
      `PluginInstaller.installUpdate(...)`;
    - sucesso: recalcula status (versão instalada atual, `updateAvailable`
      false quando atinge a do catálogo, `rollbackVersions` incluindo a antiga),
      remove arquivo de cache e notifica; falha: mantém plugin/status anterior,
      limpa cache, completa future com `PluginUpdateException`;
  - `rollback(pluginId, targetVersion)`: valida versão em
    `rollbackVersions` (`ROLLBACK_UNAVAILABLE`), chama
    `PluginInstaller.rollback(...)`, recalcula status (update volta a ficar
    disponível se alvo < catálogo), notifica;
  - `rollbackVersions(pluginId)` delega ao backup store;
  - `start()`: lê `autoCheck`/`intervalHours`; agenda verificação inicial
    após ~2 s e periódica com `scheduleWithFixedDelay`; idempotente;
  - `close()`: cancela agendamentos e encerra executores criados pelo próprio
    serviço; idempotente.
- Wiring em `Main`:
  - construir `PluginUpdatePaths` a partir de `APP_HOME`, um único
    `PluginOperationLock`, `PluginBackupStore`, `PluginUpdateSettings`,
    `PluginCatalogClient`, `PluginDownloader`, `PluginArtifactValidator`,
    `PluginInstaller`, `DefaultPluginUpdateService`;
  - `PluginUiHooks` ligado ao `AppController`: `beforeReplace` chama
    `removeMenuByPlugin(pluginId)` na EDT; `afterReplace` dispara recarga de
    menus (`app.loadMenu`) na EDT;
  - `PluginWatcherSync` ligado ao `PluginLoader`;
  - `AppController.setAppServices(...)` ganha overload com
    `PluginUpdateService` (overloads atuais preservados delegando serviço
    nulo), e `openGlobalSettings()` passa o serviço para
    `GlobalSettingsController` (construtor atual preservado com overload);
  - iniciar `service.start()` após criar `AppController` e fechar em `close`/
    saída do app.
- `GlobalSettingsController`: apenas armazenar o serviço e expor getter/uso
  interno (sem mudar UI ainda).

## Fora de escopo
- Botões/campos/feedback visual na UI (Fases 06 e 07).
- Recuperação pós-crash e notificação única (Fase 08).

## Áreas previstas
`pf4j-common/.../osgi/AppInfo.java`,
`osgi/src/main/java/com/dsg/nexusmod/updates/`,
`osgi/src/main/java/com/dsg/nexusmod/Main.java`,
`ui-core/src/main/java/com/dsg/ui/AppController.java`,
`ui-core/src/main/java/com/dsg/ui/settings/GlobalSettingsController.java`,
testes em `osgi/src/test/java/com/dsg/nexusmod/updates/`.

## Plano de execução
1. Criar `AppInfo` e implementar `DefaultPluginUpdateService` (status/check).
2. Implementar `update`/`rollback` integrando downloader, validator e
   installer com controle de operação single-flight.
3. Implementar `start`/`close` e agendamento injetável.
4. Fazer wiring em `Main`/`AppController`/`GlobalSettingsController` sem
   alterar a UI.
5. Criar testes de integração offline com `HttpServer`, `app.home` temporário
   e JARs fixture.

## Critérios de aceite
- Plugin instalado em versão menor que o catálogo gera status
  `updateAvailable=true` com `release` e `latestVersion` corretos.
- `update` instala a nova versão via pipeline da Fase 04 e atualiza status e
  backups; plugin desativado continua desativado; menus são recarregados via
  hooks.
- `rollback` restaura versão anterior e volta a oferecer atualização.
- Falha de rede/catálogo/checksum/instalação completa a future com
  `PluginUpdateException` e não corrompe o plugin instalado.
- Duas verificações simultâneas compartilham a mesma execução; update
  simultâneo do mesmo plugin é rejeitado com `OPERATION_IN_PROGRESS`.
- Verificação automática não gera exceção não tratada; verificação manual
  propaga erro para a UI.
- `close()` encerra agendador/executores; app continua compilando e iniciando.

## Testes obrigatórios
- `DefaultPluginUpdateServiceTest` (integração offline):
  - catálogo com versão nova → status atualizado e listener notificado;
  - update ativo e update de plugin desativado;
  - update com falha (hash inválido, 404, JAR inválido) mantém versão antiga;
  - rollback e rollback reversível;
  - catálogo offline na verificação automática não quebra e na manual
    retorna erro tipado;
  - troca de URL do catálogo persiste, limpa cache e busca a nova URL;
  - single-flight de `checkForUpdates` e bloqueio de operação concorrente;
  - `start()`/`close()` com agendador injetável (sem esperar 24 h);
- Comandos ao final:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

## Guardrails
- Core não importa Swing; notificações via listeners.
- Nenhuma chamada de rede no construtor ou na EDT.
- Overloads antigos de `setAppServices` e `GlobalSettingsController`
  preservados.
- Não mudar visual/UX nesta fase; atualizar `ESTADO.md` com os pontos de
  wiring e parar.
