package com.dsg.nexusmod.updates;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Armazenamento local de versões anteriores de plugins em
 * {@code plugin-backups/<pluginId>/<version>/}.
 */
public class PluginBackupStore {

    public static final String METADATA_FILE = "metadata.properties";

    public static final String KEY_VERSION = "version";
    public static final String KEY_FILE_NAME = "fileName";
    public static final String KEY_SHA256 = "sha256";
    public static final String KEY_SIZE_BYTES = "sizeBytes";
    public static final String KEY_BACKED_UP_AT = "backedUpAt";
    public static final String KEY_ORIGINAL_FILE_NAME = "originalFileName";

    private static final Logger log = LoggerFactory.getLogger(PluginBackupStore.class);
    private static final Pattern SHA256 = Pattern.compile("[0-9a-fA-F]{64}");

    private final PluginUpdatePaths paths;

    public PluginBackupStore(PluginUpdatePaths paths) {
        this.paths = Objects.requireNonNull(paths, "paths");
    }

    /**
     * Copia o JAR atual para o diretório de backup de forma atômica, grava o
     * metadata e confere a integridade da cópia.
     */
    public BackupInfo backup(Path currentJar, String pluginId, String version) {
        String safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        String safeVersion = PluginUpdatePaths.sanitizeVersion(version);
        if (currentJar == null) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.INVALID_ARTIFACT,
                    "JAR de origem do backup não informado");
        }
        Path source = currentJar.toAbsolutePath().normalize();
        if (!Files.isRegularFile(source) || !Files.isReadable(source)) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.INVALID_ARTIFACT,
                    "JAR de origem do backup não encontrado ou ilegível");
        }

        String originalFileName = source.getFileName().toString();
        String fileName = safeFileName(originalFileName, safeId, safeVersion);
        Path versionDir = paths.backupVersionDir(safeId, safeVersion);
        Path targetJar = versionDir.resolve(fileName);
        Path targetMetadata = versionDir.resolve(METADATA_FILE);

        try {
            paths.ensureDirectories();
            Files.createDirectories(versionDir);
            String sourceHash = PluginArtifactValidator.sha256(source);
            long sourceSize = Files.size(source);

            Path tempJar = Files.createTempFile(versionDir, ".backup-", ".tmp");
            Path tempMetadata = Files.createTempFile(versionDir, ".metadata-", ".tmp");
            boolean jarMoved = false;
            boolean metadataMoved = false;
            try {
                Files.copy(source, tempJar, StandardCopyOption.REPLACE_EXISTING);
                String copyHash = PluginArtifactValidator.sha256(tempJar);
                long copySize = Files.size(tempJar);
                if (copySize != sourceSize || !copyHash.equalsIgnoreCase(sourceHash)) {
                    throw new PluginUpdateException(
                            PluginUpdateErrorCode.IO_ERROR,
                            "Integridade da cópia de backup divergente");
                }

                Instant backedUpAt = Instant.now();
                Properties metadata = new Properties();
                metadata.setProperty(KEY_VERSION, safeVersion);
                metadata.setProperty(KEY_FILE_NAME, fileName);
                metadata.setProperty(KEY_SHA256, copyHash);
                metadata.setProperty(KEY_SIZE_BYTES, Long.toString(copySize));
                metadata.setProperty(KEY_BACKED_UP_AT, backedUpAt.toString());
                metadata.setProperty(KEY_ORIGINAL_FILE_NAME, originalFileName);
                try (OutputStream out = Files.newOutputStream(tempMetadata,
                        StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                        StandardOpenOption.WRITE)) {
                    metadata.store(out, null);
                }

                PluginUpdatePaths.moveAtomically(tempJar, targetJar);
                jarMoved = true;
                PluginUpdatePaths.moveAtomically(tempMetadata, targetMetadata);
                metadataMoved = true;

                return new BackupInfo(
                        safeId,
                        safeVersion,
                        fileName,
                        targetJar,
                        copyHash.toLowerCase(java.util.Locale.ROOT),
                        copySize,
                        backedUpAt,
                        originalFileName);
            } finally {
                deleteQuietly(tempJar);
                deleteQuietly(tempMetadata);
                if (jarMoved && !metadataMoved) {
                    deleteQuietly(targetJar);
                }
            }
        } catch (PluginUpdateException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.IO_ERROR,
                    "Não foi possível salvar o backup do plugin",
                    ex);
        }
    }

    /**
     * Versões de backup íntegras do plugin, ordenadas por SemVer decrescente.
     * Entradas com metadata/arquivo ausente ou hash/tamanho divergente são
     * ignoradas.
     */
    public List<String> versions(String pluginId) {
        String safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        Path pluginDir = paths.backupsDir().resolve(safeId);
        if (!Files.isDirectory(pluginDir)) {
            return List.of();
        }
        List<String> valid = new ArrayList<>();
        try (Stream<Path> children = Files.list(pluginDir)) {
            for (Path child : children.toList()) {
                if (!Files.isDirectory(child)) {
                    continue;
                }
                String versionName = child.getFileName().toString();
                if (PluginVersion.tryParse(versionName).isEmpty()) {
                    log.warn("Backup de plugin ignorado por versão inválida: {} ({})", safeId, versionName);
                    continue;
                }
                if (readValidated(safeId, versionName).isPresent()) {
                    valid.add(versionName);
                } else {
                    log.warn("Backup de plugin ignorado por integridade inválida: {} ({})", safeId, versionName);
                }
            }
        } catch (IOException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.IO_ERROR,
                    "Não foi possível listar os backups do plugin",
                    ex);
        }
        valid.sort((left, right) -> PluginVersion.parse(right).compareTo(PluginVersion.parse(left)));
        return List.copyOf(valid);
    }

    /**
     * Localiza um backup revalidando existência do arquivo, tamanho e SHA-256.
     */
    public Optional<BackupInfo> find(String pluginId, String version) {
        String safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        String safeVersion = PluginUpdatePaths.sanitizeVersion(version);
        Optional<BackupInfo> info = readValidated(safeId, safeVersion);
        if (info.isEmpty()) {
            log.warn("Backup de plugin não encontrado ou inválido: {} ({})", safeId, safeVersion);
        }
        return info;
    }

    /**
     * Mantém as {@code keep} versões mais novas e remove as antigas, incluindo
     * diretórios corrompidos/orfãos, sempre dentro de {@code backupsDir}.
     */
    public void prune(String pluginId, int keep) {
        String safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        Path pluginDir = paths.backupsDir().resolve(safeId);
        if (!Files.isDirectory(pluginDir)) {
            return;
        }
        int maxKeep = Math.max(0, keep);
        List<String> validVersions = versions(safeId);
        Set<String> keepNames = new HashSet<>(
                validVersions.subList(0, Math.min(maxKeep, validVersions.size())));

        try (Stream<Path> children = Files.list(pluginDir)) {
            for (Path child : children.toList()) {
                if (!Files.isDirectory(child)) {
                    continue;
                }
                String name = child.getFileName().toString();
                if (!keepNames.contains(name)) {
                    deleteDirectorySafely(child);
                }
            }
        } catch (IOException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.IO_ERROR,
                    "Não foi possível aplicar a retenção de backups",
                    ex);
        }
        deleteIfEmpty(pluginDir);
    }

    public void delete(String pluginId, String version) {
        String safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        String safeVersion = PluginUpdatePaths.sanitizeVersion(version);
        Path versionDir = paths.backupVersionDir(safeId, safeVersion);
        if (!Files.exists(versionDir)) {
            return;
        }
        deleteDirectorySafely(versionDir);
        deleteIfEmpty(versionDir.getParent());
    }

    private Optional<BackupInfo> readValidated(String pluginId, String versionDirName) {
        Path versionDir = paths.backupsDir().resolve(pluginId).resolve(versionDirName);
        Path metadataPath = versionDir.resolve(METADATA_FILE);
        if (!Files.isRegularFile(metadataPath)) {
            return Optional.empty();
        }
        Properties metadata = new Properties();
        try (InputStream in = Files.newInputStream(metadataPath)) {
            metadata.load(in);
        } catch (IOException | IllegalArgumentException ex) {
            return Optional.empty();
        }

        String version = trim(metadata.getProperty(KEY_VERSION));
        String fileName = trim(metadata.getProperty(KEY_FILE_NAME));
        String sha256 = trim(metadata.getProperty(KEY_SHA256));
        String sizeRaw = trim(metadata.getProperty(KEY_SIZE_BYTES));
        String backedUpRaw = trim(metadata.getProperty(KEY_BACKED_UP_AT));
        String originalFileName = trim(metadata.getProperty(KEY_ORIGINAL_FILE_NAME));

        if (version == null || !version.equals(versionDirName)) {
            return Optional.empty();
        }
        if (fileName == null || !isSafeFileName(fileName)) {
            return Optional.empty();
        }
        if (sha256 == null || !SHA256.matcher(sha256).matches()) {
            return Optional.empty();
        }
        if (originalFileName == null || backedUpRaw == null) {
            return Optional.empty();
        }
        long expectedSize;
        try {
            expectedSize = Long.parseLong(sizeRaw);
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
        if (expectedSize < 0) {
            return Optional.empty();
        }
        Instant backedUpAt;
        try {
            backedUpAt = Instant.parse(backedUpRaw);
        } catch (DateTimeParseException ex) {
            return Optional.empty();
        }

        Path jarPath = versionDir.resolve(fileName).normalize();
        if (!jarPath.startsWith(versionDir) || !Files.isRegularFile(jarPath)) {
            return Optional.empty();
        }
        try {
            long actualSize = Files.size(jarPath);
            if (actualSize != expectedSize) {
                return Optional.empty();
            }
            String actualHash = PluginArtifactValidator.sha256(jarPath);
            if (!actualHash.equalsIgnoreCase(sha256)) {
                return Optional.empty();
            }
            return Optional.of(new BackupInfo(
                    pluginId,
                    version,
                    fileName,
                    jarPath,
                    sha256.toLowerCase(java.util.Locale.ROOT),
                    expectedSize,
                    backedUpAt,
                    originalFileName));
        } catch (IOException ex) {
            return Optional.empty();
        }
    }

    private void deleteDirectorySafely(Path directory) {
        Path normalized = directory.toAbsolutePath().normalize();
        Path backupsRoot = paths.backupsDir();
        if (!normalized.startsWith(backupsRoot) || normalized.equals(backupsRoot)) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.IO_ERROR,
                    "Caminho de backup fora do diretório permitido");
        }
        try (Stream<Path> walk = Files.walk(normalized)) {
            List<Path> entries = walk.sorted(Comparator.reverseOrder()).toList();
            for (Path entry : entries) {
                Files.deleteIfExists(entry);
            }
        } catch (IOException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.IO_ERROR,
                    "Não foi possível remover o backup do plugin",
                    ex);
        }
    }

    private static void deleteIfEmpty(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return;
        }
        try {
            boolean empty;
            try (Stream<Path> children = Files.list(directory)) {
                empty = children.findAny().isEmpty();
            }
            if (empty) {
                Files.deleteIfExists(directory);
            }
        } catch (IOException ex) {
            log.debug("Falha ao limpar diretório de backup vazio: {}", directory.getFileName());
        }
    }

    private static String safeFileName(String candidate, String pluginId, String version) {
        if (candidate != null && isSafeFileName(candidate)) {
            return candidate;
        }
        return pluginId + "-" + version + ".jar";
    }

    private static boolean isSafeFileName(String name) {
        return name != null
                && !name.isBlank()
                && !".".equals(name)
                && !"..".equals(name)
                && !name.contains("/")
                && !name.contains("\\");
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.debug("Falha ao remover arquivo temporário de backup: {}", path.getFileName());
        }
    }

    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
