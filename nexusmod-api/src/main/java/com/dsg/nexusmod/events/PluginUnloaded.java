package com.dsg.nexusmod.events;

/**
 * Publicado quando um plugin é parado/descarregado do host (desativação,
 * remoção ou atualização). A UI escuta para limpar menus, painéis, rodapé,
 * controllers e contribuidores do plugin.
 */
public record PluginUnloaded(String pluginId) {
}
