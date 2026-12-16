package com.dsg.nexusmod.updates;

import java.time.Instant;
import java.util.List;

/**
 * Resultado intermediário da análise de {@code plugins.xml} por
 * {@link PluginCatalogParser}.
 *
 * <p>Contém a versão de schema detectada, o instante de atualização e as
 * entradas brutas do catálogo, antes de os metadados individuais
 * ({@code plugin.xml}) serem resolvidos em {@link PluginRelease}s pelo
 * {@link PluginCatalogClient}.</p>
 *
 * @param schemaVersion versão do schema lida do atributo
 *        {@code schemaVersion} do elemento raiz
 * @param updatedAt instante informado em {@code <updatedAt>}, ou {@code null}
 * @param entries entradas de plugin na ordem em que aparecem no XML
 */
record ParsedCatalog(
        int schemaVersion,
        Instant updatedAt,
        List<CatalogEntry> entries) {

    /**
     * Construtor canônico do registro; normaliza a lista de entradas para uma
     * cópia imutável e nunca nula.
     */
    ParsedCatalog {
        entries = entries == null ? List.of() : List.copyOf(entries);
    }
}
