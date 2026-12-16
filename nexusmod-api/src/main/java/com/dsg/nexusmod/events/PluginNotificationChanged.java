package com.dsg.nexusmod.events;

/**
 * Notifica que o estado de um plugin mudou e deve ser refletido na interface.
 *
 * <p>Publicado pelo host (ou pela infraestrutura de plugins) quando um plugin
 * é instalado, iniciado, parado ou tem seu estado alterado; a apresentação
 * atualiza indicadores, notificações e contadores associados ao plugin.</p>
 *
 * @param pluginId identificador do plugin cujo estado mudou
 * @see EventBus
 * @see PluginUnloaded
 */
public record PluginNotificationChanged(String pluginId) {
}
