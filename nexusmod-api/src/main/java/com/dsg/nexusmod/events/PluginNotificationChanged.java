package com.dsg.nexusmod.events;

/**
 * Notifica que o estado de um plugin mudou e deve ser refletido na interface.
 */
public record PluginNotificationChanged(String pluginId) {
}
