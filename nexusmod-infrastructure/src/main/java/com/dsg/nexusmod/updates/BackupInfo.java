package com.dsg.nexusmod.updates;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Objects;

/**
 * Dados de um backup local validado de uma versão de plugin.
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
