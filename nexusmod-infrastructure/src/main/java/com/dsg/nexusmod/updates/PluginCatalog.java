package com.dsg.nexusmod.updates;

import java.time.Instant;
import java.util.List;

/**
 * Catálogo de plugins resolvido, com a lista completa de releases disponíveis.
 *
 * <p>É produzido por {@link PluginCatalogClient} após combinar o
 * {@code plugins.xml} central com os metadados {@code plugin.xml} de cada
 * plugin (ou diretamente a partir do schema legado v1). As releases são
 * imutáveis e usadas pelo {@link PluginCatalogChecker} e pelo
 * {@link PluginUpdateStatusFactory} para calcular atualizações disponíveis.</p>
 *
 * @param schemaVersion versão do schema do catálogo de origem
 * @param updatedAt instante de atualização do catálogo, ou {@code null}
 * @param releases releases dos plugins em ordem imutável
 */
public record PluginCatalog(
        int schemaVersion,
        Instant updatedAt,
        List<PluginRelease> releases) {

    /**
     * Construtor canônico do registro; normaliza a lista de releases para uma
     * cópia imutável e nunca nula.
     */
    public PluginCatalog {
        releases = releases == null ? List.of() : List.copyOf(releases);
    }
}
