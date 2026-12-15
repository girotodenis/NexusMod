package com.dsg.nexusmod.updates;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Recuperação pós-crash de transações de atualização/rollback de plugins.
 * Executada na inicialização antes do monitoramento da pasta {@code plugins/};
 * nunca lança exceção para não impedir o boot.
 */
public class PluginUpdateRecovery {

    public static final String MARKER_FILE = "pending-update.properties";

    public static final String KEY_PLUGIN_ID = "pluginId";
    public static final String KEY_PREVIOUS_VERSION = "previousVersion";
    public static final String KEY_TARGET_VERSION = "targetVersion";
    public static final String KEY_STAGED_JAR = "stagedJar";
    public static final String KEY_STEP = "step";

    private static final Logger log = LoggerFactory.getLogger(PluginUpdateRecovery.class);

    public enum RecoveryAction {
        COMPLETED,
        RESTORED,
        FAILED
    }

    public record RecoveryReport(
            String pluginId,
            String previousVersion,
            String targetVersion,
            RecoveryAction action,
            String detail) {
    }

    private PluginUpdateRecovery() {
    }

    /**
     * Grava o marcador pendente de forma atômica dentro de
     * {@code plugin-backups/<pluginId>/}.
     */
    public static void writeMarker(
            PluginUpdatePaths paths,
            String pluginId,
            String previousVersion,
            String targetVersion,
            Path stagedJar,
            String step) {
        String safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        String safePrevious = PluginUpdatePaths.sanitizeVersion(previousVersion);
        String safeTarget = PluginUpdatePaths.sanitizeVersion(targetVersion);
        Path marker = markerPath(paths, safeId);
        Path temp = null;
        try {
            Files.createDirectories(marker.getParent());
            temp = Files.createTempFile(marker.getParent(), ".pending-", ".tmp");
            Properties properties = new Properties();
            properties.setProperty(KEY_PLUGIN_ID, safeId);
            properties.setProperty(KEY_PREVIOUS_VERSION, safePrevious);
            properties.setProperty(KEY_TARGET_VERSION, safeTarget);
            properties.setProperty(KEY_STAGED_JAR,
                    stagedJar == null ? "" : stagedJar.toAbsolutePath().normalize().toString());
            properties.setProperty(KEY_STEP, step == null ? "" : step.trim());
            try (OutputStream out = Files.newOutputStream(temp,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE)) {
                properties.store(out, "pending plugin update");
            }
            PluginUpdatePaths.moveAtomically(temp, marker);
            temp = null;
        } catch (IOException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.IO_ERROR,
                    "Não foi possível gravar o marcador de transação do plugin '" + safeId + "'",
                    ex);
        } finally {
            deleteQuietly(temp);
        }
    }

    public static void clearMarker(PluginUpdatePaths paths, String pluginId) {
        try {
            String safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
            deleteQuietly(markerPath(paths, safeId));
        } catch (RuntimeException ex) {
            log.warn("Não foi possível remover o marcador de atualização do plugin {}", pluginId, ex);
        }
    }

    public static Path markerPath(PluginUpdatePaths paths, String pluginId) {
        String safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        return paths.backupsDir().resolve(safeId).resolve(MARKER_FILE).toAbsolutePath().normalize();
    }

    /**
     * Percorre os marcadores pendentes e conclui a transação (quando o JAR alvo
     * já está íntegro em {@code plugins/}) ou restaura o backup da versão
     * anterior. Retorna o relatório das ações executadas.
     */
    public static List<RecoveryReport> recover(
            PluginUpdatePaths paths,
            PluginBackupStore backupStore,
            PluginArtifactValidator validator) {
        List<RecoveryReport> reports = new ArrayList<>();
        try {
            if (paths == null || backupStore == null || validator == null) {
                log.warn("Recuperação de atualizações ignorada: dependências ausentes");
                return reports;
            }
            Path backupsDir = paths.backupsDir();
            if (!Files.isDirectory(backupsDir)) {
                return reports;
            }
            List<Path> pluginDirs;
            try (Stream<Path> children = Files.list(backupsDir)) {
                pluginDirs = children
                        .filter(Files::isDirectory)
                        .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                        .toList();
            }
            for (Path pluginDir : pluginDirs) {
                Path marker = pluginDir.resolve(MARKER_FILE);
                if (!Files.isRegularFile(marker)) {
                    continue;
                }
                String dirName = pluginDir.getFileName().toString();
                try {
                    RecoveryReport report = recoverMarker(paths, backupStore, validator, pluginDir, marker);
                    if (report != null) {
                        reports.add(report);
                    }
                } catch (Throwable t) {
                    log.error("Falha ao recuperar transação pendente do plugin {}", dirName, t);
                    deleteQuietly(marker);
                    reports.add(new RecoveryReport(dirName, null, null, RecoveryAction.FAILED,
                            "falha inesperada na recuperação: " + describe(t)));
                }
            }
        } catch (Throwable t) {
            log.error("Falha ao percorrer marcadores de atualização pendentes", t);
        }
        return List.copyOf(reports);
    }

    private static RecoveryReport recoverMarker(
            PluginUpdatePaths paths,
            PluginBackupStore backupStore,
            PluginArtifactValidator validator,
            Path pluginDir,
            Path marker) {
        Properties properties;
        try (InputStream in = Files.newInputStream(marker)) {
            properties = new Properties();
            properties.load(in);
        } catch (IOException | IllegalArgumentException ex) {
            log.warn("Marcador de atualização inválido removido: {}", marker.getFileName());
            deleteQuietly(marker);
            return new RecoveryReport(pluginDir.getFileName().toString(), null, null,
                    RecoveryAction.FAILED, "marcador ilegível removido");
        }

        String safeId;
        String safePrevious;
        String safeTarget;
        try {
            safeId = PluginUpdatePaths.sanitizePluginId(trimToNull(properties.getProperty(KEY_PLUGIN_ID)));
            safePrevious = PluginUpdatePaths.sanitizeVersion(
                    trimToNull(properties.getProperty(KEY_PREVIOUS_VERSION)));
            safeTarget = PluginUpdatePaths.sanitizeVersion(
                    trimToNull(properties.getProperty(KEY_TARGET_VERSION)));
        } catch (PluginUpdateException ex) {
            log.warn("Marcador de atualização com campos inválidos removido em {}", pluginDir.getFileName());
            deleteQuietly(marker);
            return new RecoveryReport(pluginDir.getFileName().toString(), null, null,
                    RecoveryAction.FAILED, "marcador com campos inválidos removido");
        }

        if (!safeId.equals(pluginDir.getFileName().toString())) {
            log.warn("Marcador de atualização com pluginId divergente do diretório removido: {} ({})",
                    safeId, pluginDir.getFileName());
            deleteQuietly(marker);
            return new RecoveryReport(safeId, safePrevious, safeTarget,
                    RecoveryAction.FAILED, "pluginId divergente do diretório; marcador removido");
        }

        Path stagedJar = parsePath(properties.getProperty(KEY_STAGED_JAR));

        Optional<Path> validTarget = findValidPluginJar(paths.pluginsDir(), safeId, safeTarget, validator);
        if (validTarget.isPresent()) {
            cleanupStaging(paths, safeId, stagedJar);
            deleteQuietly(marker);
            log.info("Recuperação de atualização do plugin {}: transação para {} já estava concluída; marcador removido",
                    safeId, safeTarget);
            return new RecoveryReport(safeId, safePrevious, safeTarget, RecoveryAction.COMPLETED,
                    "JAR alvo " + safeTarget + " válido em plugins/; marcador e staging removidos");
        }

        Path expectedTarget = paths.pluginsDir().resolve(safeId + "-" + safeTarget + ".jar")
                .toAbsolutePath().normalize();
        if (Files.exists(expectedTarget) && expectedTarget.startsWith(paths.pluginsDir())) {
            deleteQuietly(expectedTarget);
        }

        boolean restored = false;
        String detail;
        Optional<BackupInfo> backupOpt = Optional.empty();
        try {
            backupOpt = backupStore.find(safeId, safePrevious);
        } catch (RuntimeException ex) {
            log.warn("Não foi possível localizar o backup {} do plugin {}: {}",
                    safePrevious, safeId, describe(ex));
        }
        if (backupOpt.isEmpty()) {
            detail = "backup da versão " + safePrevious + " ausente ou inválido";
        } else {
            BackupInfo backup = backupOpt.get();
            try {
                validator.validateBackupJar(backup.jarPath(), backup);
                Optional<Path> previousInstalled = findValidPluginJar(
                        paths.pluginsDir(), safeId, safePrevious, validator);
                if (previousInstalled.isEmpty()) {
                    restoreBackup(paths, backup, safeId, safePrevious);
                }
                restored = true;
                detail = "versão anterior " + safePrevious + " restaurada em plugins/";
            } catch (RuntimeException ex) {
                detail = "falha ao restaurar backup da versão " + safePrevious + ": " + describe(ex);
                log.warn("Falha ao restaurar backup do plugin {} ({}): {}", safeId, safePrevious, detail);
            }
        }

        cleanupStaging(paths, safeId, stagedJar);
        deleteQuietly(marker);

        if (restored) {
            log.info("Recuperação de atualização do plugin {}: versão {} restaurada (alvo {} descartado)",
                    safeId, safePrevious, safeTarget);
            return new RecoveryReport(safeId, safePrevious, safeTarget, RecoveryAction.RESTORED, detail);
        }

        log.error("Recuperação de atualização do plugin {}: {}; marcador e staging removidos",
                safeId, detail);
        return new RecoveryReport(safeId, safePrevious, safeTarget, RecoveryAction.FAILED, detail);
    }

    private static void restoreBackup(
            PluginUpdatePaths paths,
            BackupInfo backup,
            String pluginId,
            String version) {
        Path pluginsDir = paths.pluginsDir();
        Path destination = pluginsDir.resolve(restoreFileName(backup, pluginId, version))
                .toAbsolutePath().normalize();
        if (!destination.startsWith(pluginsDir) || destination.equals(pluginsDir)) {
            destination = pluginsDir.resolve(pluginId + "-" + version + ".jar")
                    .toAbsolutePath().normalize();
        }
        Path temp = null;
        try {
            Files.createDirectories(pluginsDir);
            temp = Files.createTempFile(pluginsDir, ".restore-", ".tmp");
            Files.copy(backup.jarPath(), temp, StandardCopyOption.REPLACE_EXISTING);
            PluginUpdatePaths.moveAtomically(temp, destination);
            temp = null;
        } catch (IOException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.IO_ERROR,
                    "Não foi possível restaurar o JAR da versão " + version,
                    ex);
        } finally {
            deleteQuietly(temp);
        }
    }

    private static String restoreFileName(BackupInfo backup, String pluginId, String version) {
        String original = backup.originalFileName();
        if (original != null
                && !original.isBlank()
                && !".".equals(original)
                && !"..".equals(original)
                && !original.contains("/")
                && !original.contains("\\")) {
            return original.trim();
        }
        return pluginId + "-" + version + ".jar";
    }

    private static Optional<Path> findValidPluginJar(
            Path pluginsDir,
            String pluginId,
            String version,
            PluginArtifactValidator validator) {
        if (!Files.isDirectory(pluginsDir)) {
            return Optional.empty();
        }
        Path expected = pluginsDir.resolve(pluginId + "-" + version + ".jar")
                .toAbsolutePath().normalize();
        if (isValidArtifact(expected, pluginId, version, validator)) {
            return Optional.of(expected);
        }
        try (Stream<Path> entries = Files.list(pluginsDir)) {
            for (Path entry : entries.toList()) {
                if (!Files.isRegularFile(entry) || !entry.getFileName().toString().endsWith(".jar")) {
                    continue;
                }
                Path normalized = entry.toAbsolutePath().normalize();
                if (!normalized.startsWith(pluginsDir)) {
                    continue;
                }
                if (isValidArtifact(normalized, pluginId, version, validator)) {
                    return Optional.of(normalized);
                }
            }
        } catch (IOException ex) {
            log.warn("Falha ao listar plugins durante a recuperação: {}", ex.getMessage());
        }
        return Optional.empty();
    }

    private static boolean isValidArtifact(
            Path jar,
            String pluginId,
            String version,
            PluginArtifactValidator validator) {
        if (!Files.isRegularFile(jar) || !Files.isReadable(jar)) {
            return false;
        }
        try {
            long size = Files.size(jar);
            String sha256 = PluginArtifactValidator.sha256(jar);
            PluginRelease synthetic = new PluginRelease(
                    pluginId,
                    version,
                    "0.0.0",
                    "",
                    "",
                    sha256,
                    size,
                    "",
                    Instant.EPOCH);
            validator.validateDownloadedJar(jar, synthetic);
            return true;
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }

    private static void cleanupStaging(PluginUpdatePaths paths, String pluginId, Path stagedJar) {
        Path cacheDir = paths.cacheDir();
        if (stagedJar != null) {
            Path normalized = stagedJar.toAbsolutePath().normalize();
            if (normalized.startsWith(cacheDir) && !normalized.equals(cacheDir)) {
                deleteQuietly(normalized);
            }
        }
        if (!Files.isDirectory(cacheDir)) {
            return;
        }
        String prefix = pluginId + "-";
        try (Stream<Path> files = Files.list(cacheDir)) {
            for (Path file : files.toList()) {
                if (!Files.isRegularFile(file)) {
                    continue;
                }
                String name = file.getFileName().toString();
                if (name.startsWith(prefix) && (name.endsWith(".part") || name.endsWith(".tmp"))) {
                    deleteQuietly(file);
                }
            }
        } catch (IOException ex) {
            log.warn("Falha ao remover arquivos temporários do cache do plugin {}: {}",
                    pluginId, ex.getMessage());
        }
    }

    private static Path parsePath(String raw) {
        String trimmed = trimToNull(raw);
        if (trimmed == null) {
            return null;
        }
        try {
            return Path.of(trimmed);
        } catch (InvalidPathException ex) {
            return null;
        }
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.debug("Falha ao remover arquivo de recuperação: {}", path.getFileName());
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
        if (message == null || message.isBlank()) {
            message = t.getClass().getSimpleName();
        }
        return message;
    }
}
