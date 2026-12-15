package com.dsg.nexusmod.updates;

/**
 * Pontos de integração da UI durante a troca de versão de um plugin.
 */
public interface PluginUiHooks {

    PluginUiHooks NOOP = new PluginUiHooks() {
    };

    default void beforeReplace(String pluginId) {
    }

    default void afterReplace(String pluginId) {
    }

    static PluginUiHooks noop() {
        return NOOP;
    }
}
