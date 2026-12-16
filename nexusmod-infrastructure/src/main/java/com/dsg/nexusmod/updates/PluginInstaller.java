package com.dsg.nexusmod.updates;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.PluginRuntime;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginState;

/**
 * Executa a troca transacional de JARs de plugins com backup, compensação em
 * falha e rollback técnico.
 *
 * <p>É a última etapa do fluxo de atualização: recebe um JAR já validado por
 * {@link PluginArtifactValidator} e garante que ele substitua o plugin
 * instalado de forma atômica e reversível. Todas as operações mutantes são
 * serializadas por {@link PluginOperationLock} (lease de escrita) e seguem o
 * protocolo:</p>
 * <ol>
 *   <li>localizar o plugin instalado e validar descritores do JAR de origem e
 *       do atual;</li>
 *   <li>notificar {@link PluginUiHooks#beforeReplace(String)};</li>
 *   <li>criar backup em {@link PluginBackupStore} e revalidá-lo;</li>
 *   <li>gravar o marcador de transação via
 *       {@link PluginUpdateRecovery#writeMarker(PluginUpdatePaths, String, String, String, Path, String)}
 *       para permitir recuperação pós-crash;</li>
 *   <li>parar/desinstalar o bundle no {@link PluginRuntime}, remover o JAR
 *       antigo, mover/copiar o novo para {@code plugins/}, instalar o bundle e
 *       verificar carga e estado;</li>
 *   <li>em sucesso: limpar marcador, notificar UI, aplicar retenção de backups;
 *       em falha: compensar reinstalando o backup (se possível), registrar
 *       erro tipado e manter o marcador para recuperação no próximo boot.</li>
 * </ol>
 *
 * <p>Também suporta instalação nova ({@link #installNew(String, String, Path)})
 * sem backup prévio e rollback ({@link #rollback(String, String)}), que
 * revalida o backup e reutiliza a mesma transação copiando o JAR restaurado
 * para não consumir o backup. Efeitos colaterais incluem manipulação de
 * arquivos em {@code plugins/}, operações no runtime PF4J/OSGi, notificações
 * à UI e sincronização de watchers.</p>
 */
public class PluginInstaller {

    private static final Logger log = LoggerFactory.getLogger(PluginInstaller.class);
    /** Nome do estado de bundle iniciado, comparado sem diferenciar caixa. */
    private static final String STARTED = "STARTED";
    /** Nome do estado de bundle não carregado. */
    private static final String NOT_LOADED = "NOT_LOADED";
    /** Nome do estado de bundle desativado. */
    private static final String DISABLED = "DISABLED";

    private final PluginRuntime osgi;
    private final PluginBackupStore backupStore;
    private final PluginOperationLock operationLock;
    private final PluginUpdatePaths paths;
    private final PluginArtifactValidator validator;
    private final PluginUiHooks uiHooks;
    private final PluginWatcherSync watcherSync;
    private final int backupKeep;

    /**
     * Cria o instalador com a retenção padrão de backups definida em
     * {@link PluginUpdateSettings#DEFAULT_BACKUP_KEEP}.
     *
     * @param osgi runtime de plugins (operações de instalação/remoção de
     *        bundle)
     * @param backupStore repositório de backups de versões anteriores
     * @param operationLock lock de operações por plugin; quando nulo, cria um
     *        novo
     * @param paths resolvedor de diretórios de plugins e cache
     * @param validator validador de JARs
     * @param uiHooks ganchos de UI; quando nulo, usa
     *        {@link PluginUiHooks#NOOP}
     * @param watcherSync sincronização com watchers de plugins; quando nulo,
     *        usa {@link PluginWatcherSync#NOOP}
     * @throws NullPointerException se algum parâmetro obrigatório for nulo
     */
    public PluginInstaller(
            PluginRuntime osgi,
            PluginBackupStore backupStore,
            PluginOperationLock operationLock,
            PluginUpdatePaths paths,
            PluginArtifactValidator validator,
            PluginUiHooks uiHooks,
            PluginWatcherSync watcherSync) {
        this(osgi, backupStore, operationLock, paths, validator, uiHooks, watcherSync,
                PluginUpdateSettings.DEFAULT_BACKUP_KEEP);
    }

    /**
     * Cria o instalador com todos os colaboradores e retenção explícita de
     * backups.
     *
     * @param osgi runtime de plugins
     * @param backupStore repositório de backups
     * @param operationLock lock de operações por plugin; quando nulo, cria um
     *        novo
     * @param paths resolvedor de diretórios de plugins e cache
     * @param validator validador de JARs
     * @param uiHooks ganchos de UI; quando nulo, usa
     *        {@link PluginUiHooks#NOOP}
     * @param watcherSync sincronização com watchers; quando nulo, usa
     *        {@link PluginWatcherSync#NOOP}
     * @param backupKeep quantidade de backups a manter; valores menores que
     *        {@link PluginUpdateSettings#MIN_BACKUP_KEEP} são elevados ao
     *        mínimo
     * @throws NullPointerException se algum parâmetro obrigatório for nulo
     */
    public PluginInstaller(
            PluginRuntime osgi,
            PluginBackupStore backupStore,
            PluginOperationLock operationLock,
            PluginUpdatePaths paths,
            PluginArtifactValidator validator,
            PluginUiHooks uiHooks,
            PluginWatcherSync watcherSync,
            int backupKeep) {
        this.osgi = Objects.requireNonNull(osgi, "osgi");
        this.backupStore = Objects.requireNonNull(backupStore, "backupStore");
        this.operationLock = operationLock != null ? operationLock : new PluginOperationLock();
        this.paths = Objects.requireNonNull(paths, "paths");
        this.validator = Objects.requireNonNull(validator, "validator");
        this.uiHooks = uiHooks != null ? uiHooks : PluginUiHooks.NOOP;
        this.watcherSync = watcherSync != null ? watcherSync : PluginWatcherSync.NOOP;
        this.backupKeep = Math.max(PluginUpdateSettings.MIN_BACKUP_KEEP, backupKeep);
    }

    /**
     * Substitui a versão instalada de um plugin pelo JAR validado de uma nova
     * versão.
     *
     * <p>Adquire o lease de escrita do lock, exige que o plugin já esteja
     * instalado (localizado pelo {@code plugin.id} nos JARs de
     * {@code plugins/}) e que a versão alvo seja diferente da atual. Valida os
     * descritores do JAR novo e do JAR atual antes de chamar
     * {@link #executeReplace(String, String, Path, CurrentPlugin, boolean, PluginUpdateErrorCode)}.</p>
     *
     * @param pluginId identificador do plugin
     * @param targetVersion versão de destino
     * @param validatedJar caminho do JAR já baixado e validado
     * @return resultado da troca com versão anterior, nova versão e backups
     *         restantes
     * @throws PluginUpdateException com
     *         {@link PluginUpdateErrorCode#INVALID_ARTIFACT},
     *         {@link PluginUpdateErrorCode#UPDATE_NOT_AVAILABLE} ou
     *         {@link PluginUpdateErrorCode#INSTALL_FAILED} em caso de falha
     */
    public UpdateResult installUpdate(String pluginId, String targetVersion, Path validatedJar) {
        String safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        String safeTarget = PluginUpdatePaths.sanitizeVersion(targetVersion);
        if (validatedJar == null) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.INVALID_ARTIFACT,
                    "JAR validado não informado");
        }
        Path sourceJar = validatedJar.toAbsolutePath().normalize();

        try (PluginOperationLock.Lease ignored = operationLock.acquireWrite()) {
            CurrentPlugin current = locateCurrentPlugin(safeId);
            if (current == null) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.UPDATE_NOT_AVAILABLE,
                        "Plugin '" + safeId + "' não está instalado em " + paths.pluginsDir());
            }
            if (safeTarget.equals(current.version())) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.UPDATE_NOT_AVAILABLE,
                        "Plugin '" + safeId + "' já está na versão " + safeTarget);
            }
            validateJarDescriptor(sourceJar, safeId, safeTarget);
            validateJarDescriptor(current.jarPath(), safeId, current.version());
            return executeReplace(safeId, safeTarget, sourceJar, current, false,
                    PluginUpdateErrorCode.INSTALL_FAILED);
        }
    }

    /**
     * Instala um plugin que ainda não está presente em {@code plugins/}.
     *
     * <p>Não cria backup porque não há versão anterior. Sob lease de escrita,
     * exige que o plugin não esteja instalado, valida o descritor, notifica a
     * UI, move o JAR para {@code plugins/<id>-<versão>.jar}, instala e inicia
     * o bundle no runtime e verifica a carga. Em qualquer falha após a cópia,
     * desinstala o bundle, remove o JAR copiado e notifica a UI novamente.</p>
     *
     * @param pluginId identificador do plugin
     * @param targetVersion versão a instalar
     * @param validatedJar caminho do JAR validado
     * @return resultado indicando instalação nova (sem versão anterior)
     * @throws PluginUpdateException com
     *         {@link PluginUpdateErrorCode#INVALID_ARTIFACT},
     *         {@link PluginUpdateErrorCode#INSTALL_NOT_AVAILABLE} ou
     *         {@link PluginUpdateErrorCode#INSTALL_FAILED} em caso de falha
     */
    public UpdateResult installNew(String pluginId, String targetVersion, Path validatedJar) {
        String safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        String safeTarget = PluginUpdatePaths.sanitizeVersion(targetVersion);
        if (validatedJar == null) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.INVALID_ARTIFACT,
                    "JAR validado não informado");
        }
        Path sourceJar = validatedJar.toAbsolutePath().normalize();
        try (PluginOperationLock.Lease ignored = operationLock.acquireWrite()) {
            if (locateCurrentPlugin(safeId) != null) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.INSTALL_NOT_AVAILABLE,
                        "Plugin '" + safeId + "' já está instalado em " + paths.pluginsDir());
            }
            validateJarDescriptor(sourceJar, safeId, safeTarget);
            try {
                uiHooks.beforeReplace(safeId);
            } catch (Throwable t) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.INSTALL_FAILED,
                        "Falha ao preparar a UI para instalar o plugin '" + safeId + "': " + describe(t),
                        t);
            }
            Path targetJar = paths.pluginsDir().resolve(safeId + "-" + safeTarget + ".jar")
                    .toAbsolutePath().normalize();
            try {
                Files.createDirectories(paths.pluginsDir());
                moveIntoPlugins(sourceJar, targetJar);
                osgi.installBundle(targetJar.toString(), true);
                verifyLoaded(safeId, safeTarget, true);
                watcherSync.onExternalInstall(safeId, targetJar);
                safeAfterReplace(safeId);
                return new UpdateResult(safeId, null, safeTarget, true, List.of());
            } catch (Throwable failure) {
                try {
                    osgi.uninstallBundle(safeId);
                } catch (Throwable t) {
                    failure.addSuppressed(t);
                }
                deleteJarInsidePlugins(targetJar);
                safeAfterReplace(safeId);
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.INSTALL_FAILED,
                        "Falha ao instalar o plugin '" + safeId + "' na versão " + safeTarget
                                + ": " + describe(failure),
                        failure);
            }
        }
    }

    /**
     * Restaura uma versão anterior a partir de um backup local.
     *
     * <p>Sanitiza id e versão, localiza e revalida o backup com
     * {@link PluginArtifactValidator#validateBackupJar(Path, BackupInfo)},
     * confirma que o plugin está instalado e em versão diferente da alvo, e
     * executa a mesma troca transacional de {@code installUpdate}, porém
     * copiando o JAR do backup (para preservá-lo) e usando códigos de erro de
     * rollback.</p>
     *
     * @param pluginId identificador do plugin
     * @param targetVersion versão de backup a restaurar
     * @return resultado da troca com versão anterior (a substituída) e nova
     *         versão (a restaurada)
     * @throws PluginUpdateException com
     *         {@link PluginUpdateErrorCode#ROLLBACK_UNAVAILABLE} ou
     *         {@link PluginUpdateErrorCode#ROLLBACK_FAILED} em caso de falha
     */
    public UpdateResult rollback(String pluginId, String targetVersion) {
        String safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        String safeTarget;
        try {
            safeTarget = PluginUpdatePaths.sanitizeVersion(targetVersion);
        } catch (PluginUpdateException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.ROLLBACK_UNAVAILABLE,
                    "Versão de rollback inválida: " + targetVersion,
                    ex);
        }

        try (PluginOperationLock.Lease ignored = operationLock.acquireWrite()) {
            Optional<BackupInfo> backupInfo = backupStore.find(safeId, safeTarget);
            if (backupInfo.isEmpty()) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.ROLLBACK_UNAVAILABLE,
                        "Backup da versão " + safeTarget + " do plugin '" + safeId + "' não disponível");
            }
            BackupInfo backup = backupInfo.get();
            try {
                validator.validateBackupJar(backup.jarPath(), backup);
            } catch (PluginUpdateException ex) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.ROLLBACK_UNAVAILABLE,
                        "Backup da versão " + safeTarget + " do plugin '" + safeId + "' é inválido",
                        ex);
            }

            CurrentPlugin current = locateCurrentPlugin(safeId);
            if (current == null) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.ROLLBACK_UNAVAILABLE,
                        "Plugin '" + safeId + "' não está instalado em " + paths.pluginsDir());
            }
            if (safeTarget.equals(current.version())) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.ROLLBACK_UNAVAILABLE,
                        "Plugin '" + safeId + "' já está na versão " + safeTarget);
            }
            validateJarDescriptor(current.jarPath(), safeId, current.version());
            return executeReplace(safeId, safeTarget, backup.jarPath(), current, true,
                    PluginUpdateErrorCode.ROLLBACK_FAILED);
        }
    }

    /**
     * Lista as versões de backup íntegras disponíveis para rollback.
     *
     * @param pluginId identificador do plugin
     * @return versões válidas em ordem decrescente de SemVer
     */
    public List<String> rollbackVersions(String pluginId) {
        return backupStore.versions(pluginId);
    }

    /**
     * Núcleo da troca transacional: notifica UI, cria e valida backup, grava o
     * marcador de recuperação, para/desinstala o bundle atual, move ou copia o
     * novo JAR, instala o bundle, verifica o estado e aplica limpeza/retenção.
     *
     * <p>Em caso de falha após o início da troca, chama
     * {@link #compensate(String, BackupInfo, CurrentPlugin, Path, boolean, Throwable)};
     * se a compensação ocorrer, o marcador é limpo; caso contrário, ele é
     * mantido para que {@link PluginUpdateRecovery} conclua ou restaure a
     * transação no próximo boot. O hook {@code afterReplace} é chamado com
     * proteção contra exceções em todos os caminhos após a criação do
     * backup.</p>
     *
     * @param pluginId identificador sanitizado do plugin
     * @param targetVersion versão sanitizada de destino
     * @param sourceJar JAR validado de origem
     * @param current plugin atualmente instalado
     * @param copySource {@code true} para copiar (rollback, preservando o
     *        backup) ou {@code false} para mover o JAR de origem
     * @param failureCode código de falha para erros desta operação
     * @return resultado da troca bem-sucedida
     * @throws PluginUpdateException se qualquer etapa falhar
     */
    private UpdateResult executeReplace(
            String pluginId,
            String targetVersion,
            Path sourceJar,
            CurrentPlugin current,
            boolean copySource,
            PluginUpdateErrorCode failureCode) {
        boolean beforeHookInvoked = false;
        try {
            uiHooks.beforeReplace(pluginId);
            beforeHookInvoked = true;
        } catch (Throwable t) {
            throw new PluginUpdateException(
                    failureCode,
                    "Falha ao preparar a UI para substituir o plugin '" + pluginId + "': " + describe(t),
                    t);
        }

        BackupInfo backup;
        try {
            backup = backupStore.backup(current.jarPath(), pluginId, current.version());
            validator.validateBackupJar(backup.jarPath(), backup);
        } catch (Throwable t) {
            if (beforeHookInvoked) {
                safeAfterReplace(pluginId);
            }
            if (t instanceof PluginUpdateException ex) {
                throw ex;
            }
            throw new PluginUpdateException(
                    failureCode,
                    "Falha ao criar backup do plugin '" + pluginId + "': " + describe(t),
                    t);
        }

        boolean startOld = current.wasStarted() && !osgi.isPluginDisabled(pluginId);
        boolean startNew = startOld;
        Path targetJar = paths.pluginsDir().resolve(pluginId + "-" + targetVersion + ".jar")
                .toAbsolutePath().normalize();

        try {
            PluginUpdateRecovery.writeMarker(paths, pluginId, current.version(), targetVersion,
                    sourceJar, "replacing");
        } catch (RuntimeException ex) {
            safeAfterReplace(pluginId);
            throw new PluginUpdateException(
                    failureCode,
                    "Falha ao registrar a transação de atualização do plugin '" + pluginId + "': "
                            + describe(ex),
                    ex);
        }

        try {
            if (current.wasStarted()) {
                osgi.stopBundle(pluginId);
            }
            osgi.uninstallBundle(pluginId);
            deleteJarInsidePlugins(current.jarPath());
            Files.createDirectories(paths.pluginsDir());
            if (copySource) {
                copyIntoPlugins(sourceJar, targetJar);
            } else {
                moveIntoPlugins(sourceJar, targetJar);
            }
            osgi.installBundle(targetJar.toString(), startNew);
            verifyLoaded(pluginId, targetVersion, startNew);
            watcherSync.onExternalInstall(pluginId, targetJar);
            PluginUpdateRecovery.clearMarker(paths, pluginId);
            safeAfterReplace(pluginId);
            safePrune(pluginId);
            return new UpdateResult(
                    pluginId,
                    current.version(),
                    targetVersion,
                    current.wasStarted(),
                    rollbackVersions(pluginId));
        } catch (Throwable failure) {
            boolean compensated = compensate(pluginId, backup, current, targetJar, startOld, failure);
            if (compensated) {
                PluginUpdateRecovery.clearMarker(paths, pluginId);
            } else {
                log.error("Transação do plugin {} permanece pendente para recuperação no próximo boot",
                        pluginId);
            }
            safeAfterReplace(pluginId);
            String message = "Falha ao substituir o plugin '" + pluginId + "' para a versão "
                    + targetVersion + (compensated
                            ? " (versão anterior restaurada)"
                            : " (falha ao restaurar a versão anterior)")
                    + ": " + describe(failure);
            throw new PluginUpdateException(failureCode, message, failure);
        }
    }

    /**
     * Localiza o JAR atualmente instalado de um plugin listando os arquivos
     * {@code .jar} de {@code pluginsDir} e lendo o {@code plugin.id} de
     * {@code plugin.properties} de cada um.
     *
     * <p>Quando mais de um candidato existe, prefere o cuja versão coincide com
     * o bundle carregado no runtime; caso contrário, escolhe o de nome
     * lexicograficamente menor. Também consulta o runtime para saber se o
     * bundle estava em estado {@code STARTED}.</p>
     *
     * @param pluginId identificador do plugin
     * @return plugin atual, ou {@code null} se não houver JAR instalado
     * @throws PluginUpdateException com
     *         {@link PluginUpdateErrorCode#IO_ERROR} se o diretório não puder
     *         ser listado
     */
    private CurrentPlugin locateCurrentPlugin(String pluginId) {
        Path pluginsDir = paths.pluginsDir();
        if (!Files.isDirectory(pluginsDir)) {
            return null;
        }

        List<Candidate> candidates = new ArrayList<>();
        try (Stream<Path> entries = Files.list(pluginsDir)) {
            for (Path entry : entries.toList()) {
                if (!Files.isRegularFile(entry) || !entry.getFileName().toString().endsWith(".jar")) {
                    continue;
                }
                Properties props = readPropertiesQuietly(entry);
                if (props == null) {
                    continue;
                }
                String id = trimToNull(props.getProperty("plugin.id"));
                if (!pluginId.equals(id)) {
                    continue;
                }
                String version = trimToNull(props.getProperty("plugin.version"));
                if (version != null) {
                    candidates.add(new Candidate(entry.toAbsolutePath().normalize(), version));
                }
            }
        } catch (IOException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.IO_ERROR,
                    "Não foi possível listar os plugins instalados",
                    ex);
        }
        if (candidates.isEmpty()) {
            return null;
        }

        Plugin loaded = findBundle(pluginId);
        String loadedVersion = loaded == null ? null : loaded.version();
        boolean wasStarted = loaded != null && loaded.state() == PluginState.STARTED;
        Candidate chosen = candidates.stream()
                .filter(candidate -> loadedVersion != null && loadedVersion.equals(candidate.version()))
                .findFirst()
                .orElseGet(() -> candidates.stream()
                        .min(Comparator.comparing(candidate -> candidate.path().getFileName().toString()))
                        .orElseThrow());
        return new CurrentPlugin(chosen.path(), chosen.version(), wasStarted);
    }

    /**
     * Procura o bundle do plugin na lista {@code osgi.bundles()}.
     *
     * @param pluginId identificador do plugin
     * @return bundle encontrado, ou {@code null} se ausente
     */
    private Plugin findBundle(String pluginId) {
        List<Plugin> bundles = osgi.bundles();
        if (bundles == null) {
            return null;
        }
        for (Plugin plugin : bundles) {
            if (pluginId.equals(plugin.getPluginId())) {
                return plugin;
            }
        }
        return null;
    }

    /**
     * Valida um JAR local contra id e versão esperados, sintetizando um
     * {@link PluginRelease} com o SHA-256 e tamanho reais para reutilizar
     * {@link PluginArtifactValidator#validateDownloadedJar(Path, PluginRelease)}.
     *
     * @param jar caminho do JAR
     * @param expectedId identificador esperado
     * @param expectedVersion versão esperada
     * @throws PluginUpdateException se o JAR estiver ausente, ilegível ou tiver
     *         descritor inconsistente
     */
    private void validateJarDescriptor(Path jar, String expectedId, String expectedVersion) {
        if (!Files.isRegularFile(jar) || !Files.isReadable(jar)) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.INVALID_ARTIFACT,
                    "JAR do plugin não encontrado ou ilegível: " + jar);
        }
        try {
            String sha256 = PluginArtifactValidator.sha256(jar);
            long size = Files.size(jar);
            PluginRelease synthetic = new PluginRelease(
                    expectedId,
                    expectedVersion,
                    "0.0.0",
                    "",
                    "",
                    sha256,
                    size,
                    "",
                    Instant.EPOCH);
            validator.validateDownloadedJar(jar, synthetic);
        } catch (PluginUpdateException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.IO_ERROR,
                    "Não foi possível ler o JAR do plugin",
                    ex);
        }
    }

    /**
     * Verifica após a instalação se o plugin aparece em
     * {@code osgiService.availablePlugins()} com a versão esperada e no estado
     * coerente com {@code expectStarted} e com a configuração de desativação.
     *
     * @param pluginId identificador do plugin
     * @param targetVersion versão esperada
     * @param expectStarted {@code true} se o plugin deveria iniciar; {@code
     *        false} se deveria permanecer desativado/não iniciado
     * @throws IllegalStateException se o plugin não estiver presente, a versão
     *         divergir ou o estado não corresponder ao esperado
     */
    private void verifyLoaded(String pluginId, String targetVersion, boolean expectStarted) {
        List<Plugin> available = osgi.availablePlugins();
        Plugin found = null;
        if (available != null) {
            for (Plugin plugin : available) {
                if (pluginId.equals(plugin.getPluginId())) {
                    found = plugin;
                    break;
                }
            }
        }
        if (found == null) {
            throw new IllegalStateException(
                    "Plugin '" + pluginId + "' não aparece em availablePlugins após a instalação");
        }
        if (!targetVersion.equals(found.version())) {
            throw new IllegalStateException(
                    "Plugin '" + pluginId + "' carregado na versão " + found.version()
                            + ", esperado " + targetVersion);
        }
        String state = found.state().name();
        if (expectStarted) {
            if (!STARTED.equalsIgnoreCase(state)) {
                throw new IllegalStateException(
                        "Plugin '" + pluginId + "' não iniciou após a atualização (estado " + state + ")");
            }
            return;
        }
        if (STARTED.equalsIgnoreCase(state)) {
            throw new IllegalStateException(
                    "Plugin '" + pluginId + "' foi iniciado indevidamente (estado " + state + ")");
        }
        boolean disabled = osgi.isPluginDisabled(pluginId);
        if (NOT_LOADED.equalsIgnoreCase(state) && !disabled) {
            throw new IllegalStateException(
                    "Plugin '" + pluginId + "' não foi carregado após a atualização");
        }
        if (DISABLED.equalsIgnoreCase(state) && !disabled) {
            throw new IllegalStateException(
                    "Plugin '" + pluginId + "' aparece desativado indevidamente após a atualização");
        }
    }

    /**
     * Tenta reverter uma troca que falhou: desinstala o bundle parcial, remove
     * o JAR alvo, copia o backup de volta para o caminho original, reinstala o
     * bundle no estado anterior e verifica a carga.
     *
     * <p>Falhas da compensação são adicionadas como exceções suprimidas à falha
     * primária e resultam em {@code false}, sinalizando que a transação deve
     * ser recuperada no próximo boot.</p>
     *
     * @param pluginId identificador do plugin
     * @param backup backup da versão anterior
     * @param current descrição do plugin antes da troca
     * @param targetJar JAR alvo que deve ser removido, se já copiado
     * @param startOld {@code true} se a versão anterior deve ser iniciada
     * @param primaryFailure falha original da troca
     * @return {@code true} se a versão anterior foi restaurada e carregada
     */
    private boolean compensate(
            String pluginId,
            BackupInfo backup,
            CurrentPlugin current,
            Path targetJar,
            boolean startOld,
            Throwable primaryFailure) {
        try {
            try {
                osgi.uninstallBundle(pluginId);
            } catch (Throwable t) {
                primaryFailure.addSuppressed(t);
            }
            if (targetJar != null) {
                deleteJarInsidePlugins(targetJar);
            }
            Path restorePath = current.jarPath().toAbsolutePath().normalize();
            Files.createDirectories(restorePath.getParent());
            copyIntoPlugins(backup.jarPath(), restorePath);
            osgi.installBundle(restorePath.toString(), startOld);
            verifyLoaded(pluginId, current.version(), startOld);
            watcherSync.onExternalInstall(pluginId, restorePath);
            return true;
        } catch (Throwable t) {
            log.error("Falha ao compensar a troca do plugin {}", pluginId, t);
            primaryFailure.addSuppressed(t);
            return false;
        }
    }

    /**
     * Move um JAR para o diretório de plugins de forma atômica, ignorando
     * quando origem e destino apontam para o mesmo arquivo.
     *
     * @param source caminho de origem
     * @param target caminho de destino
     * @throws IOException se o movimento falhar
     */
    private void moveIntoPlugins(Path source, Path target) throws IOException {
        Path normalizedSource = source.toAbsolutePath().normalize();
        Path normalizedTarget = target.toAbsolutePath().normalize();
        if (normalizedSource.equals(normalizedTarget)) {
            return;
        }
        if (Files.exists(normalizedTarget) && Files.isSameFile(normalizedSource, normalizedTarget)) {
            return;
        }
        PluginUpdatePaths.moveAtomically(normalizedSource, normalizedTarget);
    }

    /**
     * Copia um JAR para o diretório de plugins usando um arquivo temporário no
     * mesmo diretório e troca atômica, preservando a origem.
     *
     * @param source caminho de origem
     * @param target caminho de destino
     * @throws IOException se copiar ou mover falhar; o temporário é sempre
     *         removido
     */
    private static void copyIntoPlugins(Path source, Path target) throws IOException {
        Path temp = Files.createTempFile(target.getParent(), ".restore-", ".tmp");
        try {
            Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING);
            PluginUpdatePaths.moveAtomically(temp, target);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /**
     * Remove um JAR apenas se ele estiver contido em {@code pluginsDir},
     * evitando excluir arquivos de fora do diretório de plugins.
     *
     * @param jar caminho a remover, possivelmente {@code null}
     */
    private void deleteJarInsidePlugins(Path jar) {
        if (jar == null) {
            return;
        }
        Path normalized = jar.toAbsolutePath().normalize();
        if (!normalized.startsWith(paths.pluginsDir()) || normalized.equals(paths.pluginsDir())) {
            return;
        }
        try {
            Files.deleteIfExists(normalized);
        } catch (IOException ex) {
            log.warn("Não foi possível remover o JAR antigo do plugin {}", normalized, ex);
        }
    }

    /**
     * Invoca {@link PluginUiHooks#afterReplace(String)} engolindo exceções para
     * não mascarar o resultado da transação.
     *
     * @param pluginId identificador do plugin
     */
    private void safeAfterReplace(String pluginId) {
        try {
            uiHooks.afterReplace(pluginId);
        } catch (Throwable t) {
            log.warn("Falha ao recarregar a UI após substituir o plugin {}", pluginId, t);
        }
    }

    /**
     * Aplica a retenção de backups do plugin, registrando em log qualquer
     * falha.
     *
     * @param pluginId identificador do plugin
     */
    private void safePrune(String pluginId) {
        try {
            backupStore.prune(pluginId, backupKeep);
        } catch (Throwable t) {
            log.warn("Falha ao aplicar retenção de backups do plugin {}", pluginId, t);
        }
    }

    /**
     * Lê {@code plugin.properties} de um JAR ignorando arquivos que não sejam
     * JARs de plugin válidos.
     *
     * @param jar candidato a JAR
     * @return propriedades carregadas, ou {@code null} se o descritor não
     *         existir ou o arquivo for inválido
     */
    private static Properties readPropertiesQuietly(Path jar) {
        try (JarFile jarFile = new JarFile(jar.toFile())) {
            JarEntry entry = jarFile.getJarEntry("plugin.properties");
            if (entry == null || entry.isDirectory()) {
                return null;
            }
            try (InputStream in = jarFile.getInputStream(entry)) {
                Properties properties = new Properties();
                properties.load(in);
                return properties;
            }
        } catch (IOException | IllegalArgumentException ex) {
            log.trace("Ignorando arquivo que não é um JAR de plugin: {}", jar.getFileName());
            return null;
        }
    }

    /**
     * Apara espaços e retorna {@code null} para valores nulos ou vazios.
     *
     * @param value texto de entrada
     * @return texto aparado ou {@code null}
     */
    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * Extrai uma mensagem legível de uma exceção, recorrendo à causa e ao nome
     * da classe quando necessário.
     *
     * @param t exceção, possivelmente {@code null}
     * @return descrição do erro
     */
    private static String describe(Throwable t) {
        if (t == null) {
            return "erro desconhecido";
        }
        String message = t.getMessage();
        if ((message == null || message.isBlank()) && t.getCause() != null) {
            message = t.getCause().getMessage();
        }
        if (message == null || message.isBlank()) {
            message = t.getClass().getSimpleName();
        }
        return message;
    }

    /**
     * Candidato a JAR instalado descoberto por {@link #locateCurrentPlugin(String)}.
     *
     * @param path caminho absoluto normalizado do JAR
     * @param version versão lida do descritor interno
     */
    private record Candidate(Path path, String version) {
    }

    /**
     * Estado do plugin atualmente instalado antes de uma troca.
     *
     * @param jarPath caminho absoluto normalizado do JAR atual
     * @param version versão atual
     * @param wasStarted {@code true} se o bundle estava em estado
     *        {@code STARTED}
     */
    private record CurrentPlugin(Path jarPath, String version, boolean wasStarted) {
    }
}
