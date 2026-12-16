package com.dsg.nexusmod.osgi.pf4j;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;

final class LifecycleTestSettingsService implements SettingsService {

	private final Map<String, Map<String, String>> values = new LinkedHashMap<>();
	private final List<SettingsContributor> contributors = new CopyOnWriteArrayList<>();

	@Override
	public String get(String pluginId, String key, String defaultValue) {
		Map<String, String> map = values.get(pluginId);
		return map == null ? defaultValue : map.getOrDefault(key, defaultValue);
	}

	@Override
	public void set(String pluginId, String key, String value) {
		values.computeIfAbsent(pluginId, id -> new LinkedHashMap<>()).put(key, value);
	}

	@Override
	public Map<String, String> getAll(String pluginId) {
		Map<String, String> map = values.get(pluginId);
		return map == null ? new LinkedHashMap<>() : new LinkedHashMap<>(map);
	}

	@Override
	public void register(SettingsContributor contributor) {
		if (contributor != null) {
			contributors.add(contributor);
		}
	}

	@Override
	public void unregister(SettingsContributor contributor) {
		if (contributor != null) {
			contributors.removeIf(current -> current == contributor || current.id().equals(contributor.id()));
		}
	}

	@Override
	public List<SettingsContributor> getContributors() {
		return new ArrayList<>(contributors);
	}
}
