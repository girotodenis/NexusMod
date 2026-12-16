package com.dsg.nexusmod.updates;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;

final class InMemorySettingsService implements SettingsService {

    private final Map<String, Map<String, String>> values = new LinkedHashMap<>();

    @Override
    public String get(String pluginId, String key, String defaultValue) {
        Map<String, String> map = values.get(pluginId);
        if (map == null) {
            return defaultValue;
        }
        return map.getOrDefault(key, defaultValue);
    }

    @Override
    public void set(String pluginId, String key, String value) {
        values.computeIfAbsent(pluginId, k -> new LinkedHashMap<>()).put(key, value);
    }

    @Override
    public Map<String, String> getAll(String pluginId) {
        Map<String, String> map = values.get(pluginId);
        return map == null ? new LinkedHashMap<>() : new LinkedHashMap<>(map);
    }

    @Override
    public void register(SettingsContributor contributor) {
        // não utilizado nos testes
    }

    @Override
    public List<SettingsContributor> getContributors() {
        return new ArrayList<>();
    }
}
