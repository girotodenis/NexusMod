package com.dsg.nexusmod.osgi;

/**
 * Fonte de {@link PluginServices} por plugin e ponte de injeção/configuração de
 * instâncias de extensão (via anotações @Inject/@OnInit/@OnDispose).
 */
public interface PluginServicesProvider {

	PluginServices servicesFor(Plugin plugin);

	default void configureExtension(Object extension, PluginServices services) {
	}

	default void disposeExtension(Object extension) {
	}

	default void release(String pluginId) {
	}
}
