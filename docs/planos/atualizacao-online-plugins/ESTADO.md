# Estado — atualização online de plugins

Atualize este arquivo ao final de cada fase executada em sessão separada.
Legenda: `[ ]` pendente · `[~]` em andamento · `[x]` concluído.

## Quadro de fases

| Fase | Arquivo | Status | Data | Resumo / observações |
| --- | --- | --- | --- | --- |
| 1 | [01-contratos-updates-semver](01-contratos-updates-semver.md) | [x] | 2026-12-15 | Contratos `com.dsg.nexusmod.updates`, SemVer e `Plugin.homepage`; testes verdes |
| 2 | [02-catalogo-xml-cliente](02-catalogo-xml-cliente.md) | [x] | 2026-12-15 | `PluginUpdateSettings`, `PluginUpdateUrls`, `PluginCatalog`, parser XML seguro e `PluginCatalogClient` com ETag/304; 45 testes verdes |
| 3 | [03-backup-download-validacao](03-backup-download-validacao.md) | [x] | 2026-12-15 | Backup local, validação de JAR e download seguro em `com.dsg.nexusmod.updates`; 33 novos testes offline verdes |
| 4 | [04-instalacao-transacional-lock](04-instalacao-transacional-lock.md) | [x] | 2026-12-15 | Lock, hooks, watcher sync, `PluginInstaller` transacional com compensação/rollback e ajustes do adapter/loader; 88 testes em `osgi` verdes |
| 5 | [05-servico-atualizacao](05-servico-atualizacao.md) | [x] | 2026-12-15 | `AppInfo`, `DefaultPluginUpdateService` (status/update/rollback/agendamento) e wiring `Main`/`AppController`/`GlobalSettingsController`; 15 novos testes verdes |
| 6 | [06-ui-catalogo-atualizacao](06-ui-catalogo-atualizacao.md) | [ ] | — | — |
| 7 | [07-ui-rollback](07-ui-rollback.md) | [ ] | — | — |
| 8 | [08-hardening-recuperacao-docs](08-hardening-recuperacao-docs.md) | [ ] | — | — |

## Handoff atual

- **Próxima fase sugerida:** Fase 6 — UI de catálogo e atualização
  (`06-ui-catalogo-atualizacao.md`).
- **Contratos já disponíveis (Fase 1, `pf4j-common`):**
  - `com.dsg.nexusmod.updates.PluginVersion` (parser/comparador SemVer com
    `parse`, `tryParse`, `compareTo`, `major/minor/patch/prerelease/build`);
  - `com.dsg.nexusmod.updates.PluginUpdateErrorCode` (enum com todos os
    códigos previstos);
  - `com.dsg.nexusmod.updates.PluginUpdateException` (`errorCode`, mensagem,
    causa opcional);
  - records `PluginRelease`, `PluginUpdateStatus` e `DownloadProgress`;
  - interface `PluginUpdateService` (`AutoCloseable`, com os métodos do
    contrato; listeners podem ser chamados fora da EDT);
  - `com.dsg.nexusmod.osgi.Plugin`: getter/setter aditivo `homepage`
    (construtor atual preservado).
- **Contratos criados na Fase 2 (`osgi`, `com.dsg.nexusmod.updates`):**
  - `PluginUpdateSettings(SettingsService)` — namespace `system`, chaves
    `plugins.catalog.url`, `plugins.catalog.etag`,
    `plugins.catalog.lastCheckedAt`, `plugins.update.autoCheck`,
    `plugins.update.intervalHours`, `plugins.backup.keep`; precedência
    system property > `SettingsService` > padrão; `catalogUrl()`,
    `saveCatalogUrl(String)` (valida HTTPS sem credenciais e limpa ETag/
    `lastCheckedAt` ao mudar), `etag()/saveEtag`, `lastCheckedAt()/
    saveLastCheckedAt`, `clearHttpCache()`, `autoCheck()`, `intervalHours()`,
    `backupKeep()` (clamp 1..20), `defaultCatalogUrl()`; constantes
    `MAX_CATALOG_XML_BYTES` (256 KB) e `MAX_JAR_BYTES` (50 MB).
  - `PluginUpdateUrls` — `validateCatalogUrl`, `normalizePageUrl`,
    `normalizeDownloadUrl`, `resolveDownloadUrl(pageUrl, id, version,
    explicit)` (fallback `<url>releases/<id>-<version>.jar`), allowlist
    `*.github.io`, `github.com`, `objects.githubusercontent.com`,
    `raw.githubusercontent.com`; rejeita HTTP, credenciais e hosts fora da
    allowlist.
  - `PluginCatalog(int schemaVersion, Instant updatedAt,
    List<PluginRelease> releases)` e `CatalogFetchResult(PluginCatalog
    catalog, boolean notModified)`.
  - `PluginCatalogParser` (package-private) — `DocumentBuilderFactory`
    endurecido (sem DOCTYPE/entidades externas/XInclude), validação completa
    do schema v1 (ids, SemVer, `<url>`, `downloadUrl`, `sha256`, `sizeBytes`,
    `minAppVersion`, `releaseNotes`, `publishedAt`) com
    `PluginUpdateException` tipada (`CATALOG_INVALID`).
  - `PluginCatalogClient(PluginUpdateSettings)` /
    `(PluginUpdateSettings, HttpClient)` / `(settings, connectTimeout,
    requestTimeout, maxBodyBytes)` — `fetch()`/`fetchResult()`,
    `invalidateCache()`, `cachedCatalog()`; timeouts padrão 10 s/30 s,
    `Accept: application/xml`, `If-None-Match` quando há cache em memória,
    `304` mantém último catálogo (reinício sem cache refaz GET),
    limite incremental de 256 KB, redirecionamentos HTTPS, sem rede no
    construtor.
- **Comandos/testes executados na Fase 2:**
  - `mvn -B -pl pf4j-common,osgi,ui-core -am test` — 18 testes em
    `pf4j-common` e 45 em `osgi` (`PluginUpdateSettingsTest` 6,
    `PluginUpdateUrlsTest` 7, `PluginCatalogClientTest` 22, além dos 10
    existentes de `Pf4jOSGiAdapterInstallTest`), verdes;
  - `mvn -B -DskipTests package` — BUILD SUCCESS (todos os módulos).
- **Contratos criados na Fase 3 (`osgi`, `com.dsg.nexusmod.updates`):**
  - `PluginUpdatePaths` — construtores `(Path appHome)` e padrão (deriva de
    `app.home` via `HostEnvironment.resolve()`); `appHome()`, `pluginsDir()`
    (`appHome/plugins`), `cacheDir()` (`appHome/plugin-cache`),
    `backupsDir()` (`appHome/plugin-backups`), `backupVersionDir(id, version)`,
    `ensureDirectories()` (cria apenas cache/backups),
    `sanitizePluginId(String)` (`[a-z0-9._-]+`, rejeita `.`/`..`) e
    `sanitizeVersion` package-private; `moveAtomically` package-private.
  - `BackupInfo` (record) — `pluginId`, `version`, `fileName`, `jarPath`,
    `sha256`, `sizeBytes`, `backedUpAt`, `originalFileName`.
  - `PluginBackupStore(PluginUpdatePaths)` — layout
    `plugin-backups/<pluginId>/<version>/<jar>` +
    `metadata.properties` (`version`, `fileName`, `sha256`, `sizeBytes`,
    `backedUpAt`, `originalFileName`); `backup(Path, String, String)` com
    cópia temporária/atômica, hash/tamanho e verificação de integridade;
    `versions(String)` SemVer decrescente ignorando entradas inválidas;
    `find(String, String)` revalidando hash/tamanho; `prune(String, int)` e
    `delete(String, String)` circunscritos a `backupsDir`.
  - `PluginArtifactMetadata` (record) — `pluginId`, `version`, `className`,
    `homepage` (nullable).
  - `PluginArtifactValidator()` / `(long maxJarBytes)` —
    `validateDownloadedJar(Path, PluginRelease)` valida tamanho/limite,
    SHA-256, ZIP/JAR, `plugin.properties`, `plugin.id`, `plugin.version`,
    classe `plugin.class` no JAR e `plugin.homepage` HTTPS opcional;
    `validateBackupJar(Path, BackupInfo)` revalida metadata e descritor;
    erros tipados `SIZE_MISMATCH`, `CHECKSUM_MISMATCH`, `INVALID_ARTIFACT`
    e `IO_ERROR`; helpers package-private `sha256(Path)`/`toHex(byte[])`.
  - `PluginDownloader(PluginUpdatePaths, HttpClient, int maxJarBytes)` —
    `download(PluginRelease, Consumer<DownloadProgress>)` com allowlist/HTTPS
    via `PluginUpdateUrls`, redirects manuais até 5 saltos revalidando cada
    `Location`, streaming para `cacheDir/<id>-<version>.jar.part` com limite
    incremental e SHA-256 incremental, validação de tamanho/hash, promoção
    atômica para `<id>-<version>.jar`, limpeza de `.part` em erro, progresso
    com throttle 64 KB/100 ms e 100% no sucesso; `cleanupCache()` remove
    `.part`/temporários; record interno `DownloadedArtifact(path, sizeBytes,
    sha256)`; construtor package-private com timeout/`allowLocalHttp` para
    testes offline.
  - Fixture de teste `PluginJarFixture` (JARs PF4J com `JarOutputStream`) e
    `InMemorySettingsService` reutilizado; testes `PluginBackupStoreTest`,
    `PluginArtifactValidatorTest` e `PluginDownloaderTest` com `HttpServer`
    local.
- **Comandos/testes executados na Fase 3:**
  - `mvn -B -pl pf4j-common,osgi,ui-core -am test` — 18 testes em
    `pf4j-common` e 78 em `osgi` (incluindo 8 de `PluginBackupStoreTest`,
    15 de `PluginArtifactValidatorTest`, 10 de `PluginDownloaderTest`),
    verdes;
  - `mvn -B -DskipTests package` — BUILD SUCCESS (todos os módulos).
- **Contratos criados na Fase 4 (`osgi`, `com.dsg.nexusmod.updates`):**
  - `PluginOperationLock` — `ReentrantReadWriteLock(true)` com leases
    `acquireRead()`/`acquireWrite()` (`PluginOperationLock.Lease` estende
    `AutoCloseable` com `close()` idempotente); `isWriteLocked()` e
    `getReadLockCount()` para diagnóstico.
  - `PluginUiHooks` — `beforeReplace(String)`/`afterReplace(String)` com
    defaults no-op e constantes `NOOP`/`noop()`.
  - `PluginWatcherSync` — `onExternalInstall(String, Path)` e
    `onExternalRemove(String, Path)` com defaults no-op e
    `NOOP`/`noop()`.
  - `UpdateResult` (record) — `pluginId`, `previousVersion`, `newVersion`,
    `wasStarted`, `rollbackVersions` (cópia imutável).
  - `PluginInstaller(OSGiFramework, PluginBackupStore,
    PluginOperationLock, PluginUpdatePaths, PluginArtifactValidator,
    PluginUiHooks, PluginWatcherSync)` (+ overload com `backupKeep`):
    - `installUpdate(pluginId, targetVersion, validatedJar)` sob write lock:
      localiza JAR atual em `plugins/` via `plugin.properties`, captura
      estado ativo/desativado, valida JAR alvo e atual, chama
      `beforeReplace`, grava/revalida backup, `stopBundle` (se ativo),
      `uninstallBundle`, remove JAR antigo, move para
      `plugins/<id>-<version>.jar`, `installBundle(path, wasStarted &&
      !disabled)`, confirma `availablePlugins` na versão alvo, sincroniza
      watcher, `afterReplace`, `prune` e retorna `UpdateResult`; falha após
      backup remove parcial, restaura backup e reinstala versão anterior
      preservando estado, lançando `INSTALL_FAILED`; erros de pré-validação
      mantêm o plugin intacto;
    - `rollback(pluginId, targetVersion)` valida backup
      (`ROLLBACK_UNAVAILABLE` quando ausente/inválido/já instalado), faz
      backup da versão atual para reversibilidade e executa o mesmo pipeline
      copiando o JAR do backup;
    - `rollbackVersions(pluginId)` delega ao `PluginBackupStore`.
  - `Pf4jOSGiAdapter`: preenche `Plugin.homepage` em
    `bundles()`/`availablePlugins()`/`loadgetExtensions`; `backupAndRemove`
    para/dispõe, remove extensões e usa `deletePlugin` (fallback
    `unloadPlugin`) quando o caminho muda; `uninstallBundle` preserva
    `plugins.disabled`; `installBundle`/`loadgetExtensions`/`start()`/
    `restartBundle` não iniciam plugin desativado.
  - `PluginLoader`: construtor adicional
    `(OSGiFramework, Listener, PluginOperationLock)` (existentes com lock
    próprio), leitura do lock em cada varredura, monitor com varredura a cada
    2 s e implementação de `PluginWatcherSync` sincronizando `loadedPlugins`
    sem desinstalar a versão recém-instalada.
  - `Main`: `PluginOperationLock` único compartilhado injetado no
    `PluginLoader`.
  - Testes novos: `PluginOperationLockTest` (3), `PluginInstallerTest` (6),
    `PluginLoaderSyncTest` (1) e fixture instalável em `PluginJarFixture`.
- **Comandos/testes executados na Fase 4:**
  - `mvn -B -pl pf4j-common,osgi,ui-core -am test` — 18 testes em
    `pf4j-common` e 88 em `osgi` (10 `Pf4jOSGiAdapterInstallTest`, 6
    `PluginInstallerTest`, 1 `PluginLoaderSyncTest`, 3
    `PluginOperationLockTest` e 68 das fases anteriores), verdes;
  - `mvn -B -DskipTests package` — BUILD SUCCESS (todos os módulos).
- **Contratos e wiring criados na Fase 5:**
  - `com.dsg.nexusmod.osgi.AppInfo` (`pf4j-common`) — `DEFAULT_VERSION`
    (`0.0.1`) e `VERSION` SemVer sobrescrevível por `-Dapp.version` (valor
    inválido cai no padrão).
  - `DefaultPluginUpdateService` (`osgi`, `com.dsg.nexusmod.updates`) —
    implementa `PluginUpdateService`:
    - construtores com as 9 dependências (executores virtuais
      `plugin-update-worker-*`/`plugin-update-scheduler-*`) e com
      `ExecutorService`/`ScheduledExecutorService` injetáveis (o serviço
      assume os executores e os encerra no `close()`);
    - `setCatalogUrl` valida via `PluginUpdateUrls`/`PluginUpdateSettings`
      (inválido → `IllegalArgumentException` sem persistir), limpa cache do
      cliente/HTTP e status e agenda `checkForUpdates(false)` sem bloquear;
    - `checkForUpdates` single-flight (`AtomicReference<CompletableFuture<Void>>`),
      executa no executor, calcula status por plugin disponível no catálogo
      com SemVer + `minAppVersion`/`AppInfo.VERSION`, lista backups
      excluindo a versão instalada e atualiza `lastCheckedAt`; falha
      automática preserva status e completa normalmente, falha manual completa
      com `PluginUpdateException`;
    - `update`/`rollback` rejeitam operação concorrente
      (`OPERATION_IN_PROGRESS`), validam `UPDATE_NOT_AVAILABLE`/
      `ROLLBACK_UNAVAILABLE`, integram downloader/validator/installer, limpam
      cache em falha, recalculam status e notificam listeners sem lock
      (exceção de listener é isolada);
    - `start` lê `autoCheck`/`intervalHours` e agenda verificação inicial após
      2 s + periódica via `scheduleWithFixedDelay`, idempotente; `close`
      cancela agendamento e encerra executores, idempotente;
    - `statuses()`/`statusOf()`/`rollbackVersions()` expõem o estado.
  - Wiring:
    - `Main` cria `PluginUpdatePaths` a partir de `APP_HOME`, mantém um único
      `PluginOperationLock`, instancia backup store/settings/client/
      downloader/validator/installer com `PluginUiHooks` (remove menu no EDT
      antes da troca; dispara `app.loadMenu` no EDT após) e
      `PluginWatcherSync` (`PluginLoader`), injeta
      `DefaultPluginUpdateService`, chama `start()` e fecha na saída/shutdown
      hook;
    - `AppController.setAppServices(..., PluginUpdateService)` aditivo
      (overloads 2/3 args preservados delegando serviço nulo);
      `openGlobalSettings()` repassa o serviço;
    - `GlobalSettingsController` recebe e expõe `getPluginUpdateService()`
      (construtor de 4 args preservado delegando `null`; UI inalterada).
  - Testes novos: `AppInfoTest` (1) e `DefaultPluginUpdateServiceTest` (15,
    offline com `HttpServer`, `app.home` temporário, JARs `PluginJarFixture` e
    `LocalDownloader`/cliente fake): status/listener com exceção,
    `minAppVersion`, update ativo/desativado/hooks/progresso/cache, falhas
    hash/404/JAR inválido sem corromper, rollback reversível, offline
    auto/manual, `setCatalogUrl` persistência/cache/status/nova URL,
    single-flight, update concorrente, `start`/`close` com scheduler
    injetável e `autoCheck=false`.
- **Comandos/testes executados na Fase 5:**
  - `mvn -B -pl pf4j-common,osgi,ui-core -am test` — 19 testes em
    `pf4j-common` e 103 em `osgi` (incluindo 15 de
    `DefaultPluginUpdateServiceTest`), verdes;
  - `mvn -B -DskipTests package` — BUILD SUCCESS (todos os módulos).
- **Pendências/bloqueios:** nenhum.

## Histórico de sessões

- 2026-12-15 — criação dos planos, skill de execução e migração do
  `plugin-renda` para repositório próprio.
- 2026-12-15 — Fase 01 concluída: criado o pacote
  `com.dsg.nexusmod.updates` (`PluginVersion`, `PluginUpdateErrorCode`,
  `PluginUpdateException`, `PluginRelease`, `PluginUpdateStatus`,
  `DownloadProgress`, `PluginUpdateService`), campo aditivo `homepage` em
  `Plugin`, dependência JUnit test em `pf4j-common` e `PluginVersionTest`;
  `mvn -B -pl pf4j-common,osgi,ui-core -am test` e
  `mvn -B -DskipTests package` verdes. Próxima: Fase 02.
- 2026-12-15 — Fase 02 concluída: criados `PluginUpdateSettings`,
  `PluginUpdateUrls`, `PluginCatalog`, `CatalogFetchResult`,
  `PluginCatalogParser` e `PluginCatalogClient` em
  `osgi/com.dsg.nexusmod.updates`; testes offline com `HttpServer`
  (`PluginUpdateSettingsTest`, `PluginUpdateUrlsTest`,
  `PluginCatalogClientTest`); `mvn -B -pl pf4j-common,osgi,ui-core -am test`
  e `mvn -B -DskipTests package` verdes. Próxima: Fase 03.
- 2026-12-15 — Fase 03 concluída: criados `PluginUpdatePaths`, `BackupInfo`,
  `PluginBackupStore`, `PluginArtifactMetadata`, `PluginArtifactValidator` e
  `PluginDownloader` em `osgi/com.dsg.nexusmod.updates`, com fixture
  `PluginJarFixture` e testes offline (`PluginBackupStoreTest`,
  `PluginArtifactValidatorTest`, `PluginDownloaderTest`); 78 testes em `osgi`
  e 18 em `pf4j-common` verdes, `mvn -B -DskipTests package` verde. Próxima:
  Fase 04.
- 2026-12-15 — Fase 04 concluída: criados `PluginOperationLock`,
  `PluginUiHooks`, `PluginWatcherSync`, `UpdateResult` e `PluginInstaller`
  em `osgi/com.dsg.nexusmod.updates`; ajustados `Pf4jOSGiAdapter`
  (homepage, remoção segura/deletePlugin, preservação de `plugins.disabled`,
  bloqueio de início de desativado), `PluginLoader` (lock em varredura e
  `PluginWatcherSync`) e `Main` (lock compartilhado); testes
  `PluginOperationLockTest`, `PluginInstallerTest` e `PluginLoaderSyncTest`
  verdes junto com `Pf4jOSGiAdapterInstallTest`; 88 testes em `osgi` e 18 em
  `pf4j-common` verdes, `mvn -B -DskipTests package` verde. Próxima:
  Fase 05.
- 2026-12-15 — Fase 05 concluída: criados `AppInfo` em `pf4j-common` e
  `DefaultPluginUpdateService` em `osgi`; wiring de `Main` (`PluginUpdatePaths`,
  backup store, client, downloader, validator, installer, `PluginUiHooks` na
  EDT e `PluginWatcherSync` via `PluginLoader`), overloads aditivos em
  `AppController.setAppServices` e `GlobalSettingsController`; testes
  `AppInfoTest` e `DefaultPluginUpdateServiceTest` offline com `HttpServer`;
  19 testes em `pf4j-common` e 103 em `osgi` verdes,
  `mvn -B -DskipTests package` verde. Próxima: Fase 06.
