package com.dsg.nexusmod.updates;

import java.nio.file.Path;

/**
 * Sincroniza o mapa de arquivos monitorados pelo {@code PluginLoader} após
 * uma troca/remoção feita fora dele.
 *
 * <p>Quando o instalador substitui ou remove um JAR em {@code plugins/}, o
 * watcher precisa saber que a mudança foi intencional para evitar tratá-la
 * como instalação/remoção externa e para atualizar seu índice interno de
 * arquivos monitorados. A implementação padrão ({@link #NOOP}) é inerte.</p>
 */
public interface PluginWatcherSync {

    /** Implementação sem efeito, reutilizada por {@link #noop()}. */
    PluginWatcherSync NOOP = new PluginWatcherSync() {
    };

    /**
     * Notifica o watcher de que um JAR foi instalado/trocado externamente.
     * A implementação padrão não faz nada.
     *
     * @param pluginId id do plugin afetado
     * @param jar      caminho do JAR instalado
     */
    default void onExternalInstall(String pluginId, Path jar) {
    }

    /**
     * Notifica o watcher de que um JAR foi removido externamente.
     * A implementação padrão não faz nada.
     *
     * @param pluginId id do plugin afetado
     * @param jar      caminho do JAR removido
     */
    default void onExternalRemove(String pluginId, Path jar) {
    }

    /**
     * Retorna a implementação sem efeito.
     *
     * @return a instância constante {@link #NOOP}
     */
    static PluginWatcherSync noop() {
        return NOOP;
    }
}
