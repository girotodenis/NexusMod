package com.dsg.nexusmod.updates;

import java.nio.file.Path;

/**
 * Sincroniza o mapa de arquivos monitorados pelo {@code PluginLoader} após
 * uma troca/remoção feita fora dele.
 */
public interface PluginWatcherSync {

    PluginWatcherSync NOOP = new PluginWatcherSync() {
    };

    default void onExternalInstall(String pluginId, Path jar) {
    }

    default void onExternalRemove(String pluginId, Path jar) {
    }

    static PluginWatcherSync noop() {
        return NOOP;
    }
}
