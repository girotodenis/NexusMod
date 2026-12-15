package com.dsg.ui.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;

class AppearanceSettingsTest {

	@Test
	void valoresPadraoMantemCabecalhoEMenuAberto() {
		AppearanceSettings settings = new AppearanceSettings(new InMemorySettings());

		assertEquals(AppearanceSettings.DEFAULT_HEADER_TEXT, settings.headerText());
		assertEquals(AppearanceSettings.MenuStartupMode.OPEN, settings.menuStartupMode());
		assertTrue(settings.initialMenuExpanded());
	}

	@Test
	void persisteTextoDoCabecalhoEUsaPadraoQuandoVazio() {
		InMemorySettings stored = new InMemorySettings();
		AppearanceSettings settings = new AppearanceSettings(stored);

		settings.saveHeaderText("  Meu Sistema  ");
		assertEquals("Meu Sistema", settings.headerText());
		assertEquals("Meu Sistema", new AppearanceSettings(stored).headerText());

		settings.saveHeaderText("   ");
		assertEquals(AppearanceSettings.DEFAULT_HEADER_TEXT, settings.headerText());
	}

	@Test
	void modoFechadoEIniciadoEncolhidoEIgnoraUltimoEstado() {
		InMemorySettings stored = new InMemorySettings();
		AppearanceSettings settings = new AppearanceSettings(stored);

		settings.rememberMenuState(true);
		settings.saveMenuStartupMode(AppearanceSettings.MenuStartupMode.CLOSED);

		assertEquals(AppearanceSettings.MenuStartupMode.CLOSED, settings.menuStartupMode());
		assertFalse(settings.initialMenuExpanded());
	}

	@Test
	void modoLembrarRestauraUltimaAcaoDoUsuario() {
		InMemorySettings stored = new InMemorySettings();
		AppearanceSettings settings = new AppearanceSettings(stored);
		settings.saveMenuStartupMode(AppearanceSettings.MenuStartupMode.REMEMBER);
		assertTrue(settings.initialMenuExpanded());

		settings.rememberMenuState(false);

		assertFalse(new AppearanceSettings(stored).initialMenuExpanded());
		settings.rememberMenuState(true);
		assertTrue(new AppearanceSettings(stored).initialMenuExpanded());
	}

	@Test
	void valorInvalidoDeModoUsaPadrao() {
		InMemorySettings stored = new InMemorySettings();
		stored.set(AppearanceSettings.NAMESPACE, AppearanceSettings.KEY_MENU_STARTUP_MODE, "desconhecido");

		AppearanceSettings settings = new AppearanceSettings(stored);

		assertEquals(AppearanceSettings.MenuStartupMode.OPEN, settings.menuStartupMode());
	}

	@Test
	void aceitaServicoNulo() {
		AppearanceSettings settings = new AppearanceSettings(null);

		settings.saveHeaderText("Teste");
		settings.saveMenuStartupMode(AppearanceSettings.MenuStartupMode.REMEMBER);
		settings.rememberMenuState(false);

		assertEquals(AppearanceSettings.DEFAULT_HEADER_TEXT, settings.headerText());
		assertTrue(settings.initialMenuExpanded());
	}

	private static final class InMemorySettings implements SettingsService {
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
			return List.of();
		}
	}
}
