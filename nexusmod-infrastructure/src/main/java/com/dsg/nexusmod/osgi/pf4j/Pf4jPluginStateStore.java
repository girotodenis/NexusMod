package com.dsg.nexusmod.osgi.pf4j;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

import com.dsg.nexusmod.osgi.PluginStateStore;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * Persistência do estado desativado dos plugins no {@link SettingsService}.
 */
public class Pf4jPluginStateStore implements PluginStateStore {

	static final String DISABLED_KEY = "plugins.disabled";
	static final String SYSTEM_NS = "system";

	private final SettingsService settingsService;

	public Pf4jPluginStateStore(SettingsService settingsService) {
		this.settingsService = settingsService;
	}

	@Override
	public void disablePlugin(String pluginId) {
		if (pluginId == null || pluginId.isBlank()) {
			return;
		}
		Set<String> disabled = disabledIds();
		disabled.add(pluginId);
		persistDisabled(disabled);
	}

	@Override
	public void enablePlugin(String pluginId) {
		if (pluginId == null || pluginId.isBlank()) {
			return;
		}
		Set<String> disabled = disabledIds();
		disabled.remove(pluginId);
		persistDisabled(disabled);
	}

	@Override
	public boolean isPluginDisabled(String pluginId) {
		return pluginId != null && disabledIds().contains(pluginId);
	}

	void removeDisabled(String pluginId) {
		Set<String> disabled = disabledIds();
		if (disabled.remove(pluginId)) {
			persistDisabled(disabled);
		}
	}

	Set<String> disabledIds() {
		String raw = settingsService == null ? "" : settingsService.get(SYSTEM_NS, DISABLED_KEY, "");
		if (raw == null || raw.isBlank()) {
			return new LinkedHashSet<>();
		}
		return Arrays.stream(raw.split(","))
				.map(String::trim)
				.filter(s -> !s.isEmpty())
				.collect(Collectors.toCollection(LinkedHashSet::new));
	}

	private void persistDisabled(Set<String> disabled) {
		if (settingsService == null) {
			return;
		}
		settingsService.set(SYSTEM_NS, DISABLED_KEY, String.join(",", disabled));
	}
}
