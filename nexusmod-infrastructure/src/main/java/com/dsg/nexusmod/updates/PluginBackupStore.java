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
 *
 * <p>Cada diretório de versão contém o JAR copiado do diretório
 * {@code plugins/} e um arquivo {@value #METADATA_FILE} com versão, nome do
 * arquivo, SHA-256, tamanho e datas. A gravação ocorre com arquivos temporários
 * e {@link PluginUpdatePaths#moveAtomically(Path, Path)}, e a integridade da
 * cópia é conferida comparando hash e tamanho antes de publicar o backup.</p>
 *
 * <p>Colabora com {@link PluginInstaller}, que cria backups antes de trocar um
 * JAR e restaura o backup em caso de compensação/rollback, com
 * {@link PluginArtifactValidator} para calcular SHA-256 e com
 * {@link PluginUpdatePaths} para resolver diretórios sanitizados. Todas as
 * listagens ({@link #versions(String)}, {@link #find(String, String)}) revalidam
 * o conteúdo em disco, ignorando backups ausentes, corrompidos ou adulterados.
 * Deleções são restritas ao diretório raiz de backups para evitar path
 * traversal.</p>
 */
public class PluginBackupStore {

    /** Nome do arquivo de metadata presente em cada diretório de versão. */
    public static final String METADATA_FILE = "metadata.properties";

    /** Chave do metadata com a versão SemVer do backup. */
    public static final String KEY_VERSION = "version";
    /** Chave do metadata com o nome do arquivo do JAR no diretório de backup. */
    public static final String KEY_FILE_NAME = "fileName";
    /** Chave do metadata com o SHA-256 hexadecimal do JAR. */
    public static final String KEY_SHA256 = "sha256";
    /** Chave do metadata com o tamanho do JAR em bytes. */
    public static final String KEY_SIZE_BYTES = "sizeBytes";
    /** Chave do metadata com o instante ISO-8601 da criação do backup. */
    public static final String KEY_BACKED_UP_AT = "backedUpAt";
    /** Chave do metadata com o nome original do JAR em {@code plugins/}. */
    public static final String KEY_ORIGINAL_FILE_NAME = "originalFileName";

    private static final Logger log = LoggerFactory.getLogger(PluginBackupStore.class);
    private static final Pattern SHA256 = Pattern.compile("[0-9a-fA-F]{64}");

    private final PluginUpdatePaths paths;

    /**
     * Cria o repositório de backups.
     *
     * @param paths resolvedor dos diretórios de plugins, cache e backups
     * @throws NullPointerException se {@code paths} for nulo
     */
    public PluginBackupStore(PluginUpdatePaths paths) {
        this.paths = Objects.requireNonNull(paths, "paths");
    }

    /**
     * Copia o JAR atual para o diretório de backup de forma atômica, grava o
     * metadata e confere a integridade da cópia.
     *
     * <p>Os passos são: sanitizar id/versão, copiar para um arquivo temporário
     * no mesmo diretório de versão, calcular SHA-256/tamanho da origem e da
     * cópia, gravar o metadata em outro temporário e só então mover ambos
     * atomicamente para os nomes finais. Se o metadata não for movido após o
     * JAR ter sido publicado, o JAR é removido no bloco {@code finally}. Efeito
     * colateral: cria diretórios necessários e substitui backups anteriores da
     * mesma versão.</p>
     *
     * @param currentJar JAR atualmente instalado a preservar
     * @param pluginId identificador do plugin
     * @param version versão do plugin
     * @return informações do backup recém-criado, com hash em minúsculas
     * @throws PluginUpdateException se o JAR de origem estiver ausente,
     *         ilegível, a cópia divergir em integridade ou ocorrer erro de I/O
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
     *
     * @param pluginId identificador do plugin
     * @return lista imutável de versões válidas, da mais nova para a mais
     *         antiga (vazia se não houver backups)
     * @throws PluginUpdateException se o diretório de backups não puder ser
     *         listado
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
     *
     * @param pluginId identificador do plugin
     * @param version versão alvo do backup
     * @return informações do backup validado, ou vazio se ausente ou inválido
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
     *
     * <p>Somente versões validadas por {@link #versions(String)} contam para a
     * retenção; qualquer outro diretório ou arquivo de nível superior dentro do
     * diretório do plugin é removido com {@link #deleteDirectorySafely(Path)}.
     * Ao final, o diretório do plugin é excluído se ficar vazio.</p>
     *
     * @param pluginId identificador do plugin
     * @param keep quantidade de versões a manter (valores negativos são
     *        tratados como zero)
     * @throws PluginUpdateException se houver falha de I/O ou caminho fora da
     *         raiz de backups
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

    /**
     * Remove o backup completo de uma versão específica, se existir.
     *
     * @param pluginId identificador do plugin
     * @param version versão a remover
     * @throws PluginUpdateException se a remoção falhar ou o caminho escapar
     *         da raiz de backups
     */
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

    /**
     * Lê e valida um diretório de backup: metadata consistente, caminho seguro
     * dentro do diretório da versão, arquivo existente com tamanho e SHA-256
     * iguais aos registrados.
     *
     * @param pluginId identificador já sanitizado do plugin
     * @param versionDirName nome do diretório da versão
     * @return backup validado, ou vazio em qualquer divergência
     */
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

    /**
     * Remove recursivamente um diretório apenas se ele estiver contido na raiz
     * de backups.
     *
     * @param directory diretório a remover
     * @throws PluginUpdateException se o caminho não estiver dentro de
     *         {@code backupsDir} ou se ocorrer erro de I/O
     */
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

    /**
     * Remove o diretório informado somente se estiver vazio, ignorando falhas.
     *
     * @param directory diretório candidato, possivelmente {@code null}
     */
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

    /**
     * Escolhe o nome do arquivo de backup, usando o nome original apenas se
     * for seguro ou um nome gerado {@code <pluginId>-<version>.jar}.
     *
     * @param candidate nome original do arquivo
     * @param pluginId identificador sanitizado do plugin
     * @param version versão sanitizada
     * @return nome de arquivo seguro
     */
    private static String safeFileName(String candidate, String pluginId, String version) {
        if (candidate != null && isSafeFileName(candidate)) {
            return candidate;
        }
        return pluginId + "-" + version + ".jar";
    }

    /**
     * Confirma que o nome não é vazio, não é {@code .}/{@code ..} e não contém
     * separadores de diretório.
     *
     * @param name nome a verificar
     * @return {@code true} se o nome é seguro como componente de caminho
     */
    private static boolean isSafeFileName(String name) {
        return name != null
                && !name.isBlank()
                && !".".equals(name)
                && !"..".equals(name)
                && !name.contains("/")
                && !name.contains("\\");
    }

    /**
     * Remove um arquivo temporário ignorando falhas de I/O.
     *
     * @param path arquivo a remover
     */
    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.debug("Falha ao remover arquivo temporário de backup: {}", path.getFileName());
        }
    }

    /**
     * Apara espaços e converte texto vazio em {@code null}.
     *
     * @param value texto de entrada, possivelmente {@code null}
     * @return texto aparado ou {@code null} se vazio
     */
    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
