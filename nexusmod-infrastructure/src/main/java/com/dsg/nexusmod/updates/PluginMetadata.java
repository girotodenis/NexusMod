package com.dsg.nexusmod.updates;

import java.time.Instant;

/**
 * Metadados da versão publicada de um plugin, extraídos do arquivo
 * {@code plugin.xml} do próprio repositório pelo
 * {@link PluginMetadataParser}.
 *
 * <p>Representam o conteúdo de {@code <release>} (versão, URL de download,
 * SHA-256, tamanho, versão mínima do app, notas e data de publicação). O método
 * {@link #toRelease(CatalogEntry)} combina esses dados com o nome, descrição e
 * URL da página vindos da entrada do catálogo central para formar o
 * {@link PluginRelease} consumido pelo restante do serviço de atualização.</p>
 *
 * @param pluginId identificador do plugin, conferido contra o catálogo
 * @param version versão SemVer publicada
 * @param minAppVersion versão mínima do aplicativo exigida
 * @param downloadUrl URL absoluta validada do JAR
 * @param sha256 hash SHA-256 do JAR em hexadecimal minúsculo
 * @param sizeBytes tamanho do JAR em bytes
 * @param notes notas da versão exibidas ao usuário
 * @param publishedAt instante de publicação, ou {@code null}
 */
record PluginMetadata(
        String pluginId,
        String version,
        String minAppVersion,
        String downloadUrl,
        String sha256,
        long sizeBytes,
        String notes,
        Instant publishedAt) {

    /**
     * Combina os metadados desta versão com os dados de descoberta da entrada
     * do catálogo para produzir um {@link PluginRelease}.
     *
     * @param entry entrada do catálogo que originou a busca destes metadados
     * @return release completo pronto para comparação e download
     */
    PluginRelease toRelease(CatalogEntry entry) {
        return new PluginRelease(
                entry.pluginId(),
                version,
                minAppVersion,
                entry.pageUrl(),
                downloadUrl,
                sha256,
                sizeBytes,
                notes,
                publishedAt,
                entry.name(),
                entry.description());
    }
}
