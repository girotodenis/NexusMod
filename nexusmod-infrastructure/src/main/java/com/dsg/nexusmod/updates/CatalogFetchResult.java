package com.dsg.nexusmod.updates;

import java.util.Objects;

/**
 * Resultado de uma consulta ao catálogo por
 * {@link PluginCatalogClient#fetchResult()}.
 *
 * <p>Além do catálogo resolvido, informa se a resposta veio de uma
 * revalidação condicional ({@code HTTP 304 Not Modified}) usando o cache
 * interno/ETag persistido. O consumidor típico é o
 * {@link PluginCatalogChecker}, que não precisa distinguir os dois casos.</p>
 *
 * @param catalog catálogo de plugins resolvido, com releases prontos
 * @param notModified {@code true} quando o catálogo em cache foi reutilizado
 *        sem nova transferência de corpo
 */
public record CatalogFetchResult(PluginCatalog catalog, boolean notModified) {

    /**
     * Construtor canônico do registro; valida que o catálogo não é nulo.
     *
     * @throws NullPointerException se {@code catalog} for nulo
     */
    public CatalogFetchResult {
        Objects.requireNonNull(catalog, "catalog");
    }
}
