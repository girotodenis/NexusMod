# Fase 04 — Instalação transacional, rollback técnico e lock com o watcher

## Objetivo
Trocar a versão de um plugin instalado de forma transacional e segura,
corrigindo o ciclo parar/dispor/remover do PF4J, coordenando com o
`PluginLoader` (monitor de 2 s) e garantindo compensação para a versão anterior
em qualquer falha.

## Depende de
- Fase 03 (`PluginBackupStore`, `PluginArtifactValidator`, paths).

## Entrega
Em `osgi`:

- `PluginOperationLock`: `ReentrantReadWriteLock(true)` com lease
  `AutoCloseable` (`acquireRead()`, `acquireWrite()`) e liberação idempotente.
- `PluginUiHooks` (interface em `com.dsg.nexusmod.updates`):
  `beforeReplace(String pluginId)` e `afterReplace(String pluginId)`;
  implementação no-op para testes.
- `PluginWatcherSync` (interface): `onExternalInstall(String pluginId, Path jar)`
  / `onExternalRemove(String pluginId, Path jar)` para sincronizar o mapa do
  `PluginLoader` após troca feita pelo instalador; no-op padrão.
- `UpdateResult` (record: `pluginId`, `previousVersion`, `newVersion`,
  `wasStarted`, `rollbackVersions`).
- `PluginInstaller`:
  - construtor com `OSGiFramework`, `PluginBackupStore`,
    `PluginOperationLock`, `PluginUpdatePaths`, `PluginArtifactValidator`,
    `PluginUiHooks`, `PluginWatcherSync`;
  - `UpdateResult installUpdate(String pluginId, String targetVersion, Path validatedJar)`:
    1. adquire write lock; localiza JAR atual em `plugins/` lendo
       `plugin.properties`; captura estado (STARTED vs STOPPED/DISABLED) e
       versão instalada (deve ser diferente da alvo);
    2. valida JAR alvo e backup atual;
    3. chama `hooks.beforeReplace(pluginId)` (UI remove menus/telas);
    4. grava backup da versão atual com `PluginBackupStore`;
    5. para e descarrega a versão atual: `osgi.stopBundle` (se ativo),
       `osgi.uninstallBundle` (dispara `dispose`/`deletePlugin`/`unloadPlugin`),
       remove o JAR antigo de `plugins/` (sem remover o marcador de
       desativado);
    6. move o JAR validado para `plugins/<pluginId>-<targetVersion>.jar`
       (`ATOMIC_MOVE` com fallback);
    7. chama `osgi.installBundle(path, start)` com
       `start = wasStarted && !osgi.isPluginDisabled(id)`;
    8. confirma via `osgi.availablePlugins()` que o plugin está carregado na
       versão alvo; atualiza `PluginWatcherSync` com o novo caminho; chama
       `hooks.afterReplace(pluginId)`; faz `prune` dos backups; retorna
       `UpdateResult`;
    9. em qualquer falha após o passo 4: remove plugin novo parcial do PF4J,
       apaga JAR novo, restaura o JAR do backup para `plugins/`, reinstala a
       versão anterior com `start = wasStarted && !disabled`, sincroniza o
       watcher e lança `PluginUpdateException(INSTALL_FAILED, ...)` com
       causa; nunca deixa o plugin ausente;
  - `UpdateResult rollback(String pluginId, String targetVersion)`:
    valida backup via `PluginBackupStore`/`PluginArtifactValidator`; faz backup
    da versão atual (rollback reversível) e executa o mesmo pipeline
    transacional usando o JAR do backup como origem;
  - `List<String> rollbackVersions(String pluginId)`.
- Ajustes em `Pf4jOSGiAdapter`:
  - `installBundle` quando já existe plugin com mesmo `id`: parar se
    `STARTED`, disparar `OsgiPlugin::stop`, `OsgiPlugin::dispose`, remover
    extensões e `deletePlugin`/`unloadPlugin` antes de carregar o novo — sem
    quebrar o fluxo atual de hot deploy;
  - preencher `Plugin.homepage` (Fase 01) ao montar DTOs de
    `bundles()`/`availablePlugins()`/`loadgetExtensions` lendo
    `plugin.homepage` de `plugin.properties`;
  - garantir que `uninstallBundle` não apague o marcador `plugins.disabled` e
    que não inicie plugin desativado.
- `PluginLoader`:
  - overload de construtor recebendo `PluginOperationLock` (construtores
    atuais preservados, usando lock próprio);
  - cada varredura adquire read lock;
  - implementar `PluginWatcherSync` para atualizar `loadedPlugins`
    (remove entradas antigas do `pluginId` e registra novo caminho) sem
    desinstalar a versão recém-instalada na próxima varredura;
  - manter comportamento atual de instalar novos JARs e desinstalar removidos.
- `Main`: criar um único `PluginOperationLock`, injetar no
  `Pf4jOSGiAdapter` (se necessário) e no `PluginLoader`; ainda sem serviço de
  atualização/UI.

## Fora de escopo
- Serviço de consulta ao catálogo/download, UI e agendamento (Fase 05+).
- Alterar o formato de `plugin.properties` dos plugins existentes.

## Áreas previstas
`osgi/src/main/java/com/dsg/nexusmod/updates/`,
`osgi/src/main/java/com/dsg/nexusmod/osgi/PluginLoader.java`,
`osgi/src/main/java/com/dsg/nexusmod/osgi/pf4j/Pf4jOSGiAdapter.java`,
`osgi/src/main/java/com/dsg/nexusmod/Main.java`, testes em
`osgi/src/test/java/com/dsg/nexusmod/updates/` usando JARs fixture.

## Plano de execução
1. Implementar lock e `PluginWatcherSync`; adaptar `PluginLoader`.
2. Corrigir `installBundle`/`uninstallBundle` e preencher `homepage` no
   adapter; rodar testes existentes (`Pf4jOSGiAdapterInstallTest`).
3. Implementar `PluginInstaller` com transação/compensação e rollback.
4. Testar fluxos com plugin ativo, desativado, falha injetada, rollback e
   watcher ativo concorrente.

## Critérios de aceite
- Atualizar plugin ativo: nova versão carregada, antiga no backup, menus
  chamados via hooks, sem reiniciar o app.
- Atualizar plugin desativado: troca de JAR sem iniciar e marcador de
  desativado preservado.
- Falha em qualquer ponto após o backup restaura a versão/estado anterior e o
  plugin continua listado/carregado corretamente.
- Rollback restaura a versão anterior e mantém a versão substituída no backup.
- Com `PluginLoader` monitorando a pasta, atualizar para outro nome de JAR não
  faz o watcher desinstalar a versão nova.
- Testes existentes de instalação PF4J continuam passando.

## Testes obrigatórios
- `PluginOperationLockTest`: exclusão leitura/escrita e liberação.
- `PluginInstallerTest` (temp `app.home` + PF4J real + fixtures):
  update ativo, update desativado, falha de JAR/instalação com compensação,
  rollback, rollback reversível, versão não encontrada, plugin inexistente.
- `PluginLoaderSyncTest`: watcher ativo + update com mudança de nome de
  arquivo; aguardar mais de um ciclo (ex.: 3 s) e confirmar que a versão nova
  permanece instalada.
- `Pf4jOSGiAdapterInstallTest` existente sem regressão.
- Ao final:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

## Guardrails
- Nunca usar `deleteBundle` na troca (ele limpa o marcador de desativado).
- Não alterar API pública de plugins (`OsgiPlugin`, `ItemMenu`, etc.).
- Falhas sempre compensadas; logar causa original sem engolir exceção.
- Não implementar UI nem download nesta fase; atualizar `ESTADO.md` e parar.
