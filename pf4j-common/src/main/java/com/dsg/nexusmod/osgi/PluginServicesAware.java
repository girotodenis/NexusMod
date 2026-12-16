package com.dsg.nexusmod.osgi;

/**
 * Permite que o host injete {@link PluginServices} em instâncias de extensão
 * criadas pelo PF4J, sem que o plugin mantenha estado estático.
 */
public interface PluginServicesAware {

	default void bindServices(PluginServices services) {
	}
}
