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
 *
 * <p>Layout relativo a {@code app.home}:</p>
 * <ul>
 *   <li>{@code plugins/} — JARs instalados, monitorados pelo hot deploy;</li>
 *   <li>{@code plugin-cache/} — downloads parciais ({@code .part}) e
 *       temporários;</li>
 *   <li>{@code plugin-backups/} — backup da versão anterior por plugin e
 *       versão, mais o marcador {@code pending-update.properties}.</li>
 * </ul>
 *
 * <p>Os identificadores de plugin e versão são validados por
 * {@link #sanitizePluginId(String)} e {@link #sanitizeVersion(String)} antes
 * de compor caminhos, impedindo path traversal (segmentos {@code ..} ou
 * separadores de diretório). Movimentações de arquivos usam
 * {@link #moveAtomically(Path, Path)} para evitar estados parciais em caso de
 * queda do processo.</p>
 */
public final class PluginUpdatePaths {

    /** Padrão aceito para ids de plugin. */
    private static final Pattern PLUGIN_ID = Pattern.compile("[a-z0-9._-]+");
    /** Padrão aceito para um segmento de diretório de versão. */
    private static final Pattern VERSION_SEGMENT = Pattern.compile("[0-9A-Za-z][0-9A-Za-z.+_-]*");

    /** Raiz da aplicação, normalizada e absoluta. */
    private final Path appHome;
    /** Diretório de plugins instalados ({@code app.home/plugins}). */
    private final Path pluginsDir;
    /** Diretório de cache de downloads ({@code app.home/plugin-cache}). */
    private final Path cacheDir;
    /** Diretório de backups ({@code app.home/plugin-backups}). */
    private final Path backupsDir;

    /**
     * Cria o layout a partir do {@code app.home} resolvido por
     * {@link HostEnvironment}.
     */
    public PluginUpdatePaths() {
        this(HostEnvironment.resolve().getAppHome());
    }

    /**
     * Cria o layout a partir de um {@code app.home} explícito.
     *
     * @param appHome diretório raiz da aplicação
     * @throws IllegalArgumentException se {@code appHome} for nulo
     */
    public PluginUpdatePaths(Path appHome) {
        this.appHome = normalize(appHome, "appHome");
        this.pluginsDir = this.appHome.resolve("plugins");
        this.cacheDir = this.appHome.resolve("plugin-cache");
        this.backupsDir = this.appHome.resolve("plugin-backups");
    }

    /**
     * Retorna a raiz da aplicação.
     *
     * @return caminho absoluto normalizado de {@code app.home}
     */
    public Path appHome() {
        return appHome;
    }

    /**
     * Retorna o diretório de plugins instalados.
     *
     * @return caminho de {@code plugins/}
     */
    public Path pluginsDir() {
        return pluginsDir;
    }

    /**
     * Retorna o diretório de cache de downloads.
     *
     * @return caminho de {@code plugin-cache/}
     */
    public Path cacheDir() {
        return cacheDir;
    }

    /**
     * Retorna o diretório de backups.
     *
     * @return caminho de {@code plugin-backups/}
     */
    public Path backupsDir() {
        return backupsDir;
    }

    /**
     * Compõe o diretório de backup de uma versão específica de um plugin,
     * sanitizando id e versão antes de resolver os segmentos.
     *
     * @param pluginId id do plugin
     * @param version  versão do plugin
     * @return caminho {@code plugin-backups/<pluginId>/<version>}
     * @throws PluginUpdateException se o id ou a versão forem inválidos
     */
    public Path backupVersionDir(String pluginId, String version) {
        return backupsDir
                .resolve(sanitizePluginId(pluginId))
                .resolve(sanitizeVersion(version));
    }

    /**
     * Cria os diretórios de cache e backups. {@code plugins/} não é criado
     * aqui.
     *
     * @throws PluginUpdateException com código
     *                               {@link PluginUpdateErrorCode#IO_ERROR} se
     *                               a criação falhar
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
     *
     * @param pluginId id a validar (pode ser nulo)
     * @return o id aparado e validado
     * @throws PluginUpdateException se o id for nulo, vazio, {@code .},
     *                               {@code ..} ou contiver caracteres fora do
     *                               padrão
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

    /**
     * Valida a versão de plugin usada como nome de diretório, rejeitando
     * valores vazios, segmentos relativos ({@code .}, {@code ..}) e textos que
     * contenham {@code ..}.
     *
     * @param version versão a validar
     * @return a versão sanitizada (aparada)
     * @throws PluginUpdateException se a versão for inválida
     */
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

    /**
     * Move um arquivo substituindo o destino de forma atômica quando o sistema
     * de arquivos suporta {@code ATOMIC_MOVE}. Se a operação atômica não for
     * suportada (por exemplo, em certos mounts), recorre a um move comum com
     * {@code REPLACE_EXISTING}.
     *
     * @param source arquivo de origem
     * @param target arquivo de destino (substituído se existir)
     * @throws IOException se a movimentação falhar
     */
    static void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Converte para caminho absoluto normalizado e valida que não é nulo.
     *
     * @param path caminho a normalizar
     * @param name nome do parâmetro, usado na mensagem de erro
     * @return caminho absoluto normalizado
     * @throws IllegalArgumentException se {@code path} for nulo
     */
    private static Path normalize(Path path, String name) {
        if (path == null) {
            throw new IllegalArgumentException(name + " não pode ser nulo");
        }
        return path.toAbsolutePath().normalize();
    }

    /**
     * Cria a exceção padronizada de id de plugin inválido.
     *
     * @return exceção com código {@link PluginUpdateErrorCode#INVALID_ARTIFACT}
     */
    private static PluginUpdateException invalidId() {
        return new PluginUpdateException(
                PluginUpdateErrorCode.INVALID_ARTIFACT,
                "Id de plugin inválido");
    }

    /**
     * Cria a exceção padronizada de versão de plugin inválida.
     *
     * @return exceção com código {@link PluginUpdateErrorCode#INVALID_ARTIFACT}
     */
    private static PluginUpdateException invalidVersion() {
        return new PluginUpdateException(
                PluginUpdateErrorCode.INVALID_ARTIFACT,
                "Versão de plugin inválida");
    }

    /**
     * Compara este layout com outro objeto. Dois layouts são iguais quando
     * compartilham o mesmo {@code appHome} normalizado (os demais diretórios
     * são derivados dele).
     *
     * @param obj objeto a comparar
     * @return {@code true} se {@code obj} for outro {@code PluginUpdatePaths}
     *         com o mesmo {@code appHome}
     */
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

    /**
     * Retorna o hash code baseado exclusivamente em {@code appHome},
     * coerente com {@link #equals(Object)}.
     *
     * @return hash code do caminho raiz
     */
    @Override
    public int hashCode() {
        return Objects.hashCode(appHome);
    }

    /**
     * Retorna uma representação textual legível contendo {@code appHome}.
     *
     * @return descrição do layout de diretórios
     */
    @Override
    public String toString() {
        return "PluginUpdatePaths [appHome=" + appHome + "]";
    }
}
