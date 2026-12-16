package com.dsg.nexusmod.osgi;

/**
 * Composição interna dos ports de runtime de plugins usada pela
 * infraestrutura (PF4J + filesystem). A apresentação depende apenas do
 * use-case {@code PluginManagementUseCase}.
 */
public interface PluginRuntime extends PluginLifecycle, PluginRepository, PluginStateStore, PluginExtensionRegistry {
}
