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
 */
public class PluginUpdateMaintenance {

    private static final Logger log = LoggerFactory.getLogger(PluginUpdateMaintenance.class);

    private final PluginUpdatePaths paths;
    private final PluginBackupStore backupStore;
    private final PluginArtifactValidator validator;

    public PluginUpdateMaintenance(
            PluginUpdatePaths paths,
            PluginBackupStore backupStore,
            PluginArtifactValidator validator) {
        this.paths = paths;
        this.backupStore = backupStore;
        this.validator = validator;
    }

    public void run(int backupKeep) {
        cleanupCache();
        cleanupBackups(backupKeep);
    }

    /**
     * Remove arquivos temporários ({@code *.part}, {@code *.tmp},
     * {@code .tmp-*}, {@code .download-*}) do cache de downloads.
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

    private static boolean isCacheTemporary(Path file) {
        String name = file.getFileName().toString();
        return name.endsWith(".part")
                || name.endsWith(".tmp")
                || name.startsWith(".tmp-")
                || name.startsWith(".download-");
    }

    private static boolean isBackupTemporary(Path file) {
        String name = file.getFileName().toString();
        return name.endsWith(".tmp")
                || name.startsWith(".backup-")
                || name.startsWith(".metadata-")
                || name.startsWith(".pending-")
                || name.startsWith(".restore-");
    }
}
