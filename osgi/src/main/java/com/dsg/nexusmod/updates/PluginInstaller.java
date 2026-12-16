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

import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginState;

/**
 * Executa a troca transacional de JARs de plugins com backup, compensação em
 * falha e rollback técnico.
 */
public class PluginInstaller {

    private static final Logger log = LoggerFactory.getLogger(PluginInstaller.class);
    private static final String STARTED = "STARTED";
    private static final String NOT_LOADED = "NOT_LOADED";
    private static final String DISABLED = "DISABLED";

    private final OSGiFramework osgi;
    private final PluginBackupStore backupStore;
    private final PluginOperationLock operationLock;
    private final PluginUpdatePaths paths;
    private final PluginArtifactValidator validator;
    private final PluginUiHooks uiHooks;
    private final PluginWatcherSync watcherSync;
    private final int backupKeep;

    public PluginInstaller(
            OSGiFramework osgi,
            PluginBackupStore backupStore,
            PluginOperationLock operationLock,
            PluginUpdatePaths paths,
            PluginArtifactValidator validator,
            PluginUiHooks uiHooks,
            PluginWatcherSync watcherSync) {
        this(osgi, backupStore, operationLock, paths, validator, uiHooks, watcherSync,
                PluginUpdateSettings.DEFAULT_BACKUP_KEEP);
    }

    public PluginInstaller(
            OSGiFramework osgi,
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

    public List<String> rollbackVersions(String pluginId) {
        return backupStore.versions(pluginId);
    }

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

    private static void copyIntoPlugins(Path source, Path target) throws IOException {
        Path temp = Files.createTempFile(target.getParent(), ".restore-", ".tmp");
        try {
            Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING);
            PluginUpdatePaths.moveAtomically(temp, target);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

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

    private void safeAfterReplace(String pluginId) {
        try {
            uiHooks.afterReplace(pluginId);
        } catch (Throwable t) {
            log.warn("Falha ao recarregar a UI após substituir o plugin {}", pluginId, t);
        }
    }

    private void safePrune(String pluginId) {
        try {
            backupStore.prune(pluginId, backupKeep);
        } catch (Throwable t) {
            log.warn("Falha ao aplicar retenção de backups do plugin {}", pluginId, t);
        }
    }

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

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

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

    private record Candidate(Path path, String version) {
    }

    private record CurrentPlugin(Path jarPath, String version, boolean wasStarted) {
    }
}
