package com.dsg.ui.settings;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;

class PluginUpdateNotificationTrackerTest {

	@Test
	void notificaUmaVezPorVersaoENotificaVersaoFutura() {
		StoringSettings settings = new StoringSettings();
		PluginUpdateNotificationTracker tracker = new PluginUpdateNotificationTracker(settings);

		assertTrue(tracker.shouldNotify("plugin-demo", "2.0.0"));
		tracker.markNotified("plugin-demo", "2.0.0");
		assertFalse(tracker.shouldNotify("plugin-demo", "2.0.0"));
		assertFalse(tracker.shouldNotify("plugin-demo", "1.9.0"));
		assertEquals("2.0.0", settings.get("system", "plugins.update.lastNotified.plugin-demo", ""));

		assertTrue(tracker.shouldNotify("plugin-demo", "2.1.0"));
		tracker.markNotified("plugin-demo", "2.1.0");
		assertFalse(tracker.shouldNotify("plugin-demo", "2.1.0"));
		assertTrue(tracker.shouldNotify("outro-plugin", "2.1.0"));
	}

	@Test
	void persisteMarcacaoEntreInstancias() {
		StoringSettings settings = new StoringSettings();
		PluginUpdateNotificationTracker first = new PluginUpdateNotificationTracker(settings);
		first.markNotified("plugin-demo", "2.0.0");

		PluginUpdateNotificationTracker second = new PluginUpdateNotificationTracker(settings);

		assertFalse(second.shouldNotify("plugin-demo", "2.0.0"));
		assertTrue(second.shouldNotify("plugin-demo", "2.0.1"));
	}

	@Test
	void toleraErroDoSettingsServiceSemImpedirNotificacao() {
		SettingsService failing = new FailingSettingsService();
		PluginUpdateNotificationTracker tracker = new PluginUpdateNotificationTracker(failing);

		assertDoesNotThrow(() -> assertTrue(tracker.shouldNotify("plugin-demo", "2.0.0")));
		assertDoesNotThrow(() -> tracker.markNotified("plugin-demo", "2.0.0"));
		assertFalse(tracker.shouldNotify("plugin-demo", "2.0.0"));
		assertTrue(tracker.shouldNotify("plugin-demo", "2.0.1"));
	}

	@Test
	void aceitaServicoNuloUsandoApenasMemoria() {
		PluginUpdateNotificationTracker tracker = new PluginUpdateNotificationTracker(null);

		assertTrue(tracker.shouldNotify("plugin-demo", "2.0.0"));
		tracker.markNotified("plugin-demo", "2.0.0");
		assertFalse(tracker.shouldNotify("plugin-demo", "2.0.0"));
	}

	private static final class StoringSettings implements SettingsService {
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
		}

		@Override
		public List<SettingsContributor> getContributors() {
			return new ArrayList<>();
		}
	}

	private static final class FailingSettingsService implements SettingsService {
		@Override
		public String get(String pluginId, String key, String defaultValue) {
			throw new IllegalStateException("falha simulada de leitura");
		}

		@Override
		public void set(String pluginId, String key, String value) {
			throw new IllegalStateException("falha simulada de escrita");
		}

		@Override
		public Map<String, String> getAll(String pluginId) {
			throw new IllegalStateException("falha simulada");
		}

		@Override
		public void register(SettingsContributor contributor) {
		}

		@Override
		public List<SettingsContributor> getContributors() {
			return List.of();
		}
	}
}
