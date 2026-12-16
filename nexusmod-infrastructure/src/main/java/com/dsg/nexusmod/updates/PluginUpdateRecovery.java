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
 *
 * <p>Antes de modificar a pasta {@code plugins/}, o {@link PluginInstaller}
 * grava um marcador {@value #MARKER_FILE} em
 * {@code plugin-backups/<pluginId>/}, descrito com as chaves
 * {@value #KEY_PLUGIN_ID}, {@value #KEY_PREVIOUS_VERSION},
 * {@value #KEY_TARGET_VERSION}, {@value #KEY_STAGED_JAR} e
 * {@value #KEY_STEP}. Se o processo cair no meio da troca, esta classe lê o
 * marcador no próximo boot e decide:</p>
 * <ul>
 *   <li><b>COMPLETED</b> — o JAR da versão alvo já está íntegro em
 *       {@code plugins/}; limpa staging e marcador;</li>
 *   <li><b>RESTORED</b> — o alvo não é válido; valida o backup, restaura a
 *       versão anterior em {@code plugins/} e remove marcador/staging;</li>
 *   <li><b>FAILED</b> — marcador ilegível/inválido, backup ausente ou falha ao
 *       restaurar; registra log e remove os artefatos para não repetir o erro a
 *       cada boot.</li>
 * </ul>
 *
 * <p>Os caminhos do marcador são saneados (ver {@link PluginUpdatePaths}) e a
 * restauração usa cópia para arquivo temporário seguida de
 * {@link PluginUpdatePaths#moveAtomically(Path, Path)} para manter a escrita
 * atômica. Falhas de I/O e validação são isoladas por plugin e nunca
 * propagadas ao boot.</p>
 */
public class PluginUpdateRecovery {

    /** Nome do arquivo marcador de transação pendente dentro do backup do plugin. */
    public static final String MARKER_FILE = "pending-update.properties";

    /** Chave do id do plugin no marcador. */
    public static final String KEY_PLUGIN_ID = "pluginId";
    /** Chave da versão anterior (backup) no marcador. */
    public static final String KEY_PREVIOUS_VERSION = "previousVersion";
    /** Chave da versão alvo (em instalação) no marcador. */
    public static final String KEY_TARGET_VERSION = "targetVersion";
    /** Chave do caminho do JAR preparado no cache no marcador. */
    public static final String KEY_STAGED_JAR = "stagedJar";
    /** Chave do passo corrente da transação no marcador. */
    public static final String KEY_STEP = "step";

    /** Logger de recuperação. */
    private static final Logger log = LoggerFactory.getLogger(PluginUpdateRecovery.class);

    /**
     * Resultado da recuperação de um marcador pendente.
     */
    public enum RecoveryAction {
        /** A versão alvo já estava íntegra em {@code plugins/}. */
        COMPLETED,
        /** A versão anterior foi restaurada a partir do backup. */
        RESTORED,
        /** Não foi possível concluir nem restaurar; restos foram limpos. */
        FAILED
    }

    /**
     * Relatório de recuperação de um plugin.
     *
     * @param pluginId        id do plugin (ou nome do diretório quando o
     *                        marcador era ilegível)
     * @param previousVersion versão anterior declarada no marcador
     * @param targetVersion   versão alvo declarada no marcador
     * @param action          ação efetivamente executada
     * @param detail          descrição textual da ação/falha
     */
    public record RecoveryReport(
            String pluginId,
            String previousVersion,
            String targetVersion,
            RecoveryAction action,
            String detail) {
    }

    /**
     * Construtor privado: a classe é utilitária e expõe apenas métodos
     * estáticos.
     */
    private PluginUpdateRecovery() {
    }

    /**
     * Grava o marcador pendente de forma atômica dentro de
     * {@code plugin-backups/<pluginId>/}.
     *
     * <p>O conteúdo é escrito primeiro em um arquivo temporário
     * ({@code .pending-*.tmp}) e depois movido atomicamente para
     * {@value #MARKER_FILE} via {@link PluginUpdatePaths#moveAtomically}, de
     * modo que um crash no meio da gravação não deixe um marcador parcial. O
     * id e as versões são saneados antes de compor o caminho.</p>
     *
     * @param paths           layout de diretórios
     * @param pluginId        id do plugin (validado)
     * @param previousVersion versão anterior que poderá ser restaurada
     * @param targetVersion   versão alvo da atualização
     * @param stagedJar       JAR preparado no cache (pode ser {@code null})
     * @param step            identificador textual do passo corrente
     * @throws PluginUpdateException se o id/versão forem inválidos ou se a
     *                               gravação falhar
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

    /**
     * Remove o marcador pendente de um plugin, ignorando falhas de remoção ou
     * id inválido (registrando em log).
     *
     * @param paths    layout de diretórios
     * @param pluginId id do plugin
     */
    public static void clearMarker(PluginUpdatePaths paths, String pluginId) {
        try {
            String safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
            deleteQuietly(markerPath(paths, safeId));
        } catch (RuntimeException ex) {
            log.warn("Não foi possível remover o marcador de atualização do plugin {}", pluginId, ex);
        }
    }

    /**
     * Calcula o caminho absoluto e normalizado do marcador do plugin em
     * {@code plugin-backups/<pluginId>/pending-update.properties}.
     *
     * @param paths    layout de diretórios
     * @param pluginId id do plugin (validado)
     * @return caminho absoluto normalizado do marcador
     * @throws PluginUpdateException se o id do plugin for inválido
     */
    public static Path markerPath(PluginUpdatePaths paths, String pluginId) {
        String safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        return paths.backupsDir().resolve(safeId).resolve(MARKER_FILE).toAbsolutePath().normalize();
    }

    /**
     * Percorre os marcadores pendentes e conclui a transação (quando o JAR alvo
     * já está íntegro em {@code plugins/}) ou restaura o backup da versão
     * anterior. Retorna o relatório das ações executadas.
     *
     * <p>Percorre os subdiretórios de {@code plugin-backups/} em ordem
     * determinística; qualquer falha (inclusive {@link Throwable}) é capturada
     * e convertida em um {@link RecoveryReport} com ação
     * {@link RecoveryAction#FAILED}, preservando a garantia de que o método
     * nunca lança exceção e não impede o boot da aplicação.</p>
     *
     * @param paths       layout de diretórios
     * @param backupStore armazenamento de backups para localizar/restaurar
     * @param validator   validador para confirmar a integridade dos JARs
     * @return lista imutável de relatórios das ações executadas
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

    /**
     * Recupera um marcador individual: valida seu conteúdo, saneia os campos,
     * verifica se o pluginId coincide com o diretório, conclui a transação se
     * o alvo estiver íntegro ou restaura o backup da versão anterior. Sempre
     * remove o marcador e os temporários de staging ao final.
     *
     * @param paths       layout de diretórios
     * @param backupStore armazenamento de backups
     * @param validator   validador de JARs
     * @param pluginDir   diretório de backup do plugin
     * @param marker      arquivo marcador a processar
     * @return relatório da ação, ou {@code null} se nada foi processado
     */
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

    /**
     * Copia o JAR do backup para um temporário em {@code plugins/} e o move
     * atomicamente para o nome final, preservando o nome original do arquivo
     * quando seguro.
     *
     * @param paths    layout de diretórios
     * @param backup   backup a restaurar
     * @param pluginId id do plugin
     * @param version  versão restaurada
     * @throws PluginUpdateException se a cópia/movimentação falhar
     */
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

    /**
     * Determina o nome de arquivo a usar ao restaurar um backup: reutiliza o
     * nome original quando simples (sem separadores nem {@code .}/{@code ..});
     * caso contrário, gera {@code <pluginId>-<version>.jar}.
     *
     * @param backup   backup cujo nome original será considerado
     * @param pluginId id do plugin
     * @param version  versão restaurada
     * @return nome de arquivo seguro
     */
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

    /**
     * Procura em {@code plugins/} um JAR válido para o plugin/versão,
     * começando pelo nome convencional {@code <id>-<version>.jar} e depois
     * varrendo outros {@code .jar}. Cada candidato precisa estar dentro de
     * {@code pluginsDir} e passar em {@link #isValidArtifact}.
     *
     * @param pluginsDir diretório de plugins
     * @param pluginId   id do plugin
     * @param version    versão esperada
     * @param validator  validador de artefatos
     * @return caminho do JAR válido, se encontrado
     */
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

    /**
     * Valida um JAR candidato durante a recuperação calculando tamanho e
     * SHA-256 e delegando ao
     * {@link PluginArtifactValidator#validateDownloadedJar(Path, PluginRelease)}
     * com um {@link PluginRelease} sintético. Exceções de I/O ou validação
     * resultam em {@code false}.
     *
     * @param jar       JAR candidato
     * @param pluginId  id do plugin
     * @param version   versão esperada
     * @param validator validador de artefatos
     * @return {@code true} se o JAR for legível e válido para o plugin/versão
     */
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

    /**
     * Remove o JAR preparado no cache (quando dentro de {@code plugin-cache/})
     * e arquivos temporários {@code <pluginId>-*.part}/{@code .tmp} do cache.
     *
     * @param paths     layout de diretórios
     * @param pluginId  id do plugin
     * @param stagedJar caminho do JAR preparado, se conhecido
     */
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

    /**
     * Converte uma string em {@link Path}, retornando {@code null} quando
     * vazia, em branco ou inválida para o sistema de arquivos.
     *
     * @param raw string a converter
     * @return caminho convertido ou {@code null}
     */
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

    /**
     * Apaga um arquivo ignorando falhas de I/O e caminhos nulos, registrando
     * falhas apenas em nível debug.
     *
     * @param path arquivo a remover (pode ser {@code null})
     */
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

    /**
     * Apara espaços em branco e converte strings vazias em {@code null}.
     *
     * @param value valor de entrada (pode ser {@code null})
     * @return valor aparado ou {@code null}
     */
    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * Produz uma descrição curta e legível de uma exceção, usando a mensagem
     * quando presente e o nome simples da classe caso contrário.
     *
     * @param t exceção (pode ser {@code null})
     * @return descrição textual do erro
     */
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
