package com.dsg.nexusmod.updates;

import java.net.URI;

/**
 * Entrada do catálogo central de plugins, após a análise de
 * {@code plugins.xml}.
 *
 * <p>No schema v2 ({@code schemaVersion="2"}) a entrada contém apenas os dados
 * de descoberta ({@code id}, {@code name}, {@code description} e {@code url});
 * os metadados da versão atual são buscados depois em
 * {@link #metadataUrl()}. No schema legado v1 os metadados completos já vêm
 * embutidos no próprio catálogo e são preservados em
 * {@link #legacyRelease()}.</p>
 *
 * @param pluginId identificador único do plugin no catálogo
 * @param name nome exibido na interface
 * @param description descrição curta do plugin
 * @param pageUrl URL normalizada da página do plugin no GitHub Pages
 * @param legacyRelease release completo embutido no schema v1, ou {@code null}
 *        quando a entrada é do schema v2
 */
record CatalogEntry(
        String pluginId,
        String name,
        String description,
        String pageUrl,
        PluginRelease legacyRelease) {

    /**
     * Cria uma entrada a partir de um release legado do schema v1, mantendo o
     * objeto {@link PluginRelease} original.
     *
     * @param release release completo obtido do catálogo no formato antigo
     * @return entrada de catálogo marcada como legada
     */
    static CatalogEntry fromLegacyRelease(PluginRelease release) {
        return new CatalogEntry(
                release.pluginId(),
                release.name(),
                release.description(),
                release.pageUrl(),
                release);
    }

    /**
     * Indica se a entrada carrega um release completo embutido no catálogo
     * (schema v1), evitando a busca individual de metadados.
     *
     * @return {@code true} se a entrada trouxe o release legado
     */
    boolean isLegacy() {
        return legacyRelease != null;
    }

    /**
     * Resolve a URL absoluta do arquivo {@code plugin.xml} do plugin a partir
     * da URL de sua página no catálogo.
     *
     * @return URL absoluta dos metadados da versão publicada
     */
    String metadataUrl() {
        return URI.create(pageUrl).resolve(PluginCatalogClient.METADATA_FILE_NAME).toString();
    }
}
