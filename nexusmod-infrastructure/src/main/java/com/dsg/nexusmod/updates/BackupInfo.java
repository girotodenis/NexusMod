package com.dsg.nexusmod.updates;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Objects;

/**
 * Instantâneo imutável de um backup local validado de uma versão de plugin.
 *
 * <p>Cada instância representa um JAR copiado para
 * {@code plugin-backups/<pluginId>/<versão>/} por {@link PluginBackupStore},
 * acompanhado do metadata necessário para revalidá-lo (tamanho e SHA-256)
 * antes de uma restauração. É usado pelo
 * {@link PluginArtifactValidator#validateBackupJar(Path, BackupInfo)} e pelo
 * {@link PluginInstaller} durante o rollback e a compensação de uma troca
 * transacional que falhou.</p>
 *
 * @param pluginId identificador sanitizado do plugin
 * @param version versão SemVer armazenada no backup
 * @param fileName nome do arquivo do JAR dentro do diretório de backup
 * @param jarPath caminho absoluto normalizado do JAR de backup
 * @param sha256 hash SHA-256 do JAR em hexadecimal minúsculo
 * @param sizeBytes tamanho do JAR em bytes
 * @param backedUpAt instante em que o backup foi criado
 * @param originalFileName nome original do arquivo no diretório de plugins
 */
public record BackupInfo(
        String pluginId,
        String version,
        String fileName,
        Path jarPath,
        String sha256,
        long sizeBytes,
        Instant backedUpAt,
        String originalFileName) {

    /**
     * Construtor canônico do registro; valida que os componentes obrigatórios
     * não são nulos.
     *
     * @throws NullPointerException se qualquer componente obrigatório for nulo
     */
    public BackupInfo {
        Objects.requireNonNull(pluginId, "pluginId");
        Objects.requireNonNull(version, "version");
        Objects.requireNonNull(fileName, "fileName");
        Objects.requireNonNull(jarPath, "jarPath");
        Objects.requireNonNull(sha256, "sha256");
        Objects.requireNonNull(backedUpAt, "backedUpAt");
        Objects.requireNonNull(originalFileName, "originalFileName");
    }
}
