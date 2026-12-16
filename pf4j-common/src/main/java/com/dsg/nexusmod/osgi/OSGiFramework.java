package com.dsg.nexusmod.osgi;

/**
 * Fachada do framework de plugins do host. Os papéis foram segregados em
 * {@link PluginLifecycle}, {@link PluginRepository}, {@link PluginStateStore} e
 * {@link PluginExtensionRegistry}; os métodos continuam disponíveis por esta
 * interface para compatibilidade.
 */
public interface OSGiFramework extends PluginLifecycle, PluginRepository, PluginStateStore, PluginExtensionRegistry {
}
