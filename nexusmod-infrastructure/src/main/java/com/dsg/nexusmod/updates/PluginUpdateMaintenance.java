package com.dsg.nexusmod.updates;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Manutenção executada na inicialização: limpeza de temporários no cache,
 * remoção de backups corrompidos e aplicação da retenção configurada.
 *
 * <p>É executada uma vez no boot (após a recuperação de transações pendentes e
 * antes do monitoramento contínuo da pasta {@code plugins/}). As operações são
 * tolerantes a falhas: erros de I/O ou de validação são registrados em log e
 * não interrompem a inicialização. Backups corrompidos são detectados
 * revalidando o JAR contra o {@link BackupInfo} e o
 * {@link PluginArtifactValidator}, e a retenção é aplicada por plugin via
 * {@link PluginBackupStore#prune(String, int)}.</p>
 *
 * @see PluginUpdatePaths
 * @see PluginBackupStore
 */
public class PluginUpdateMaintenance {

    /** Logger de manutenção e limpeza. */
    private static final Logger log = LoggerFactory.getLogger(PluginUpdateMaintenance.class);

    /** Layout de diretórios (cache e backups). */
    private final PluginUpdatePaths paths;
    /** Armazenamento de backups consultado e podado. */
    private final PluginBackupStore backupStore;
    /** Validador usado para revalidar backups existentes. */
    private final PluginArtifactValidator validator;

    /**
     * Cria a rotina de manutenção.
     *
     * @param paths       layout de diretórios de atualização
     * @param backupStore armazenamento de backups
     * @param validator   validador de integridade de JARs/backups
     */
    public PluginUpdateMaintenance(
            PluginUpdatePaths paths,
            PluginBackupStore backupStore,
            PluginArtifactValidator validator) {
        this.paths = paths;
        this.backupStore = backupStore;
        this.validator = validator;
    }

    /**
     * Executa a manutenção completa: limpa temporários do cache e depois
     * revalida/poda os backups conforme {@code backupKeep}.
     *
     * @param backupKeep número máximo de versões de backup a manter por plugin
     */
    public void run(int backupKeep) {
        cleanupCache();
        cleanupBackups(backupKeep);
    }

    /**
     * Remove arquivos temporários ({@code *.part}, {@code *.tmp},
     * {@code .tmp-*}, {@code .download-*}) do cache de downloads.
     *
     * @return quantidade de arquivos removidos
     */
    public int cleanupCache() {
        if (paths == null) {
            return 0;
        }
        Path cacheDir = paths.cacheDir();
        if (!Files.isDirectory(cacheDir)) {
            return 0;
        }
        int removed = 0;
        try (Stream<Path> files = Files.list(cacheDir)) {
            for (Path file : files.toList()) {
                if (!Files.isRegularFile(file) || !isCacheTemporary(file)) {
                    continue;
                }
                try {
                    if (Files.deleteIfExists(file)) {
                        removed++;
                    }
                } catch (IOException ex) {
                    log.warn("Falha ao remover temporário do cache: {}", file.getFileName());
                }
            }
        } catch (IOException ex) {
            log.warn("Falha ao limpar o cache de plugins", ex);
        }
        return removed;
    }

    /**
     * Revalida os backups existentes, remove entradas corrompidas e aplica a
     * retenção de {@code backupKeep} versões por plugin.
     *
     * @param backupKeep número máximo de versões de backup a manter por plugin
     * @return quantidade de backups corrompidos removidos
     */
    public int cleanupBackups(int backupKeep) {
        if (paths == null || backupStore == null || validator == null) {
            return 0;
        }
        Path backupsDir = paths.backupsDir();
        if (!Files.isDirectory(backupsDir)) {
            return 0;
        }
        int removed = 0;
        List<Path> pluginDirs;
        try (Stream<Path> children = Files.list(backupsDir)) {
            pluginDirs = children
                    .filter(Files::isDirectory)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
        } catch (IOException ex) {
            log.warn("Falha ao listar os backups de plugins", ex);
            return 0;
        }

        for (Path pluginDir : pluginDirs) {
            String pluginId = pluginDir.getFileName().toString();
            try {
                PluginUpdatePaths.sanitizePluginId(pluginId);
            } catch (RuntimeException ex) {
                log.warn("Diretório de backup ignorado por id inválido: {}", pluginId);
                continue;
            }
            removed += removeCorruptedBackups(pluginId, pluginDir);
            cleanupBackupTemps(pluginDir);
            try {
                backupStore.prune(pluginId, backupKeep);
            } catch (RuntimeException ex) {
                log.warn("Falha ao aplicar retenção de backups do plugin {}: {}", pluginId, ex.getMessage());
            }
        }
        return removed;
    }

    /**
     * Remove backups corrompidos de um plugin: para cada diretório de versão
     * SemVer válido, consulta o {@link BackupInfo} e valida o JAR; se ausente,
     * inválido ou divergente, apaga o backup pelo
     * {@link PluginBackupStore#delete(String, String)}.
     *
     * @param pluginId id do plugin
     * @param pluginDir diretório de backups do plugin
     * @return quantidade de backups removidos
     */
    private int removeCorruptedBackups(String pluginId, Path pluginDir) {
        int removed = 0;
        List<Path> versionDirs;
        try (Stream<Path> children = Files.list(pluginDir)) {
            versionDirs = children.filter(Files::isDirectory).toList();
        } catch (IOException ex) {
            log.warn("Falha ao inspecionar backups do plugin {}", pluginId, ex);
            return 0;
        }
        for (Path versionDir : versionDirs) {
            String version = versionDir.getFileName().toString();
            if (PluginVersion.tryParse(version).isEmpty()) {
                continue;
            }
            boolean valid = false;
            String reason = "metadata/arquivo ausente ou divergente";
            try {
                Optional<BackupInfo> found = backupStore.find(pluginId, version);
                if (found.isPresent()) {
                    try {
                        validator.validateBackupJar(found.get().jarPath(), found.get());
                        valid = true;
                    } catch (RuntimeException ex) {
                        reason = "JAR inválido: " + ex.getMessage();
                    }
                }
            } catch (RuntimeException ex) {
                reason = ex.getMessage();
            }
            if (!valid) {
                try {
                    backupStore.delete(pluginId, version);
                    removed++;
                    log.warn("Backup corrompido removido do plugin {} (versão {}): {}",
                            pluginId, version, reason);
                } catch (RuntimeException ex) {
                    log.warn("Falha ao remover backup corrompido {} ({})", pluginId, version, ex);
                }
            }
        }
        return removed;
    }

    /**
     * Remove arquivos temporários criados durante a gravação de backups
     * (sufixo {@code .tmp} ou prefixos {@code .backup-}, {@code .metadata-},
     * {@code .pending-} e {@code .restore-}) dentro do diretório do plugin.
     *
     * @param pluginDir diretório de backups do plugin
     */
    private void cleanupBackupTemps(Path pluginDir) {
        try (Stream<Path> walk = Files.walk(pluginDir)) {
            for (Path entry : walk.toList()) {
                if (!Files.isRegularFile(entry) || !isBackupTemporary(entry)) {
                    continue;
                }
                try {
                    Files.deleteIfExists(entry);
                } catch (IOException ex) {
                    log.debug("Falha ao remover temporário de backup: {}", entry.getFileName());
                }
            }
        } catch (IOException ex) {
            log.debug("Falha ao limpar temporários de backup em {}", pluginDir.getFileName());
        }
    }

    /**
     * Indica se o arquivo no cache de downloads é temporário e pode ser
     * removido com segurança ({@code *.part}, {@code *.tmp}, {@code .tmp-*} e
     * {@code .download-*}).
     *
     * @param file arquivo candidato
     * @return {@code true} se o nome corresponder a um padrão temporário
     */
    private static boolean isCacheTemporary(Path file) {
        String name = file.getFileName().toString();
        return name.endsWith(".part")
                || name.endsWith(".tmp")
                || name.startsWith(".tmp-")
                || name.startsWith(".download-");
    }

    /**
     * Indica se o arquivo dentro de {@code plugin-backups/} é um temporário de
     * backup/metadata/restauração.
     *
     * @param file arquivo candidato
     * @return {@code true} se o nome corresponder a um padrão temporário de
     *         backup
     */
    private static boolean isBackupTemporary(Path file) {
        String name = file.getFileName().toString();
        return name.endsWith(".tmp")
                || name.startsWith(".backup-")
                || name.startsWith(".metadata-")
                || name.startsWith(".pending-")
                || name.startsWith(".restore-");
    }
}
