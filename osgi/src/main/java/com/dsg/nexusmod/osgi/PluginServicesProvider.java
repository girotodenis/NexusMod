package com.dsg.nexusmod.osgi;

/**
 * Fonte de {@link PluginServices} por plugin para o adaptador PF4J do host.
 */
public interface PluginServicesProvider {

	PluginServices servicesFor(Plugin plugin);

	default CoreResourses legacyFor(Plugin plugin) {
		PluginServices services = servicesFor(plugin);
		return new CoreResourses(services.session(), null, plugin, services.settings(), services.install(),
				services.environment(), services.events(), services.updates(), services.scope());
	}

	default void release(String pluginId) {
	}
}
