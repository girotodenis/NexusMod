package com.dsg.nexusmod.application;

import java.util.List;

import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInstallService;

/**
 * Use-case de gerenciamento do ciclo de vida e do conjunto de plugins visível
 * para a camada de apresentação.
 */
public interface PluginManagementUseCase {

	List<Plugin> bundles();

	List<Plugin> availablePlugins();

	void copyInstallBundle(String canonicalPath);

	void disablePlugin(String pluginId);

	void enablePlugin(String pluginId);

	boolean isPluginDisabled(String pluginId);

	void deleteBundle(String pluginId);

	PluginInstallService installService();
}
