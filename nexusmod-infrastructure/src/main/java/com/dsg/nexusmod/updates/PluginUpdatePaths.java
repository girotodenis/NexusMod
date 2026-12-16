package com.dsg.nexusmod.updates;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.regex.Pattern;

import com.dsg.nexusmod.osgi.HostEnvironment;

/**
 * Diretórios usados pela atualização online de plugins. Cache e backups ficam
 * fora de {@code plugins/} para não serem capturados pelo watcher/hot deploy.
 */
public final class PluginUpdatePaths {

    private static final Pattern PLUGIN_ID = Pattern.compile("[a-z0-9._-]+");
    private static final Pattern VERSION_SEGMENT = Pattern.compile("[0-9A-Za-z][0-9A-Za-z.+_-]*");

    private final Path appHome;
    private final Path pluginsDir;
    private final Path cacheDir;
    private final Path backupsDir;

    public PluginUpdatePaths() {
        this(HostEnvironment.resolve().getAppHome());
    }

    public PluginUpdatePaths(Path appHome) {
        this.appHome = normalize(appHome, "appHome");
        this.pluginsDir = this.appHome.resolve("plugins");
        this.cacheDir = this.appHome.resolve("plugin-cache");
        this.backupsDir = this.appHome.resolve("plugin-backups");
    }

    public Path appHome() {
        return appHome;
    }

    public Path pluginsDir() {
        return pluginsDir;
    }

    public Path cacheDir() {
        return cacheDir;
    }

    public Path backupsDir() {
        return backupsDir;
    }

    public Path backupVersionDir(String pluginId, String version) {
        return backupsDir
                .resolve(sanitizePluginId(pluginId))
                .resolve(sanitizeVersion(version));
    }

    /**
     * Cria os diretórios de cache e backups. {@code plugins/} não é criado
     * aqui.
     */
    public void ensureDirectories() {
        try {
            Files.createDirectories(cacheDir);
            Files.createDirectories(backupsDir);
        } catch (IOException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.IO_ERROR,
                    "Não foi possível preparar os diretórios de atualização",
                    ex);
        }
    }

    /**
     * Valida o id do plugin contra {@code [a-z0-9._-]+}, rejeitando segmentos
     * que escapariam de um diretório.
     */
    public static String sanitizePluginId(String pluginId) {
        if (pluginId == null || pluginId.isBlank()) {
            throw invalidId();
        }
        String trimmed = pluginId.trim();
        if (!PLUGIN_ID.matcher(trimmed).matches() || ".".equals(trimmed) || "..".equals(trimmed)) {
            throw invalidId();
        }
        return trimmed;
    }

    static String sanitizeVersion(String version) {
        if (version == null || version.isBlank()) {
            throw invalidVersion();
        }
        String trimmed = version.trim();
        if (!VERSION_SEGMENT.matcher(trimmed).matches()
                || ".".equals(trimmed)
                || "..".equals(trimmed)
                || trimmed.contains("..")) {
            throw invalidVersion();
        }
        return trimmed;
    }

    static void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Path normalize(Path path, String name) {
        if (path == null) {
            throw new IllegalArgumentException(name + " não pode ser nulo");
        }
        return path.toAbsolutePath().normalize();
    }

    private static PluginUpdateException invalidId() {
        return new PluginUpdateException(
                PluginUpdateErrorCode.INVALID_ARTIFACT,
                "Id de plugin inválido");
    }

    private static PluginUpdateException invalidVersion() {
        return new PluginUpdateException(
                PluginUpdateErrorCode.INVALID_ARTIFACT,
                "Versão de plugin inválida");
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof PluginUpdatePaths other)) {
            return false;
        }
        return Objects.equals(appHome, other.appHome);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(appHome);
    }

    @Override
    public String toString() {
        return "PluginUpdatePaths [appHome=" + appHome + "]";
    }
}
