package com.dsg.nexusmod.osgi;

import java.util.Map;

/**
 * Persistência de configurações isoladas por plugin.
 */
public interface PluginSettingsRepository {

	String get(String pluginId, String key, String defaultValue);

	void set(String pluginId, String key, String value);

	Map<String, String> getAll(String pluginId);
}
