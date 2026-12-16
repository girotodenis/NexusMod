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
	void larguraPadraoDoMenuEAutomatica() {
		AppearanceSettings settings = new AppearanceSettings(new InMemorySettings());

		assertEquals(AppearanceSettings.MenuWidthMode.AUTO, settings.menuWidthMode());
		assertTrue(settings.menuWidthAuto());
		assertEquals(AppearanceSettings.DEFAULT_MENU_WIDTH, settings.menuWidth());
	}

	@Test
	void persisteModoLarguraELimitaIntervalo() {
		InMemorySettings stored = new InMemorySettings();
		AppearanceSettings settings = new AppearanceSettings(stored);

		settings.saveMenuWidthMode(AppearanceSettings.MenuWidthMode.FIXED);
		settings.saveMenuWidth(320);

		AppearanceSettings reloaded = new AppearanceSettings(stored);
		assertEquals(AppearanceSettings.MenuWidthMode.FIXED, reloaded.menuWidthMode());
		assertFalse(reloaded.menuWidthAuto());
		assertEquals(320, reloaded.menuWidth());

		settings.saveMenuWidth(10);
		assertEquals(AppearanceSettings.MIN_MENU_WIDTH, settings.menuWidth());
		settings.saveMenuWidth(9999);
		assertEquals(AppearanceSettings.MAX_MENU_WIDTH, settings.menuWidth());
	}

	@Test
	void valoresInvalidosDeLarguraUsamPadrao() {
		InMemorySettings stored = new InMemorySettings();
		stored.set(AppearanceSettings.NAMESPACE, AppearanceSettings.KEY_MENU_WIDTH, "abc");
		stored.set(AppearanceSettings.NAMESPACE, AppearanceSettings.KEY_MENU_WIDTH_MODE, "desconhecido");

		AppearanceSettings settings = new AppearanceSettings(stored);

		assertEquals(AppearanceSettings.MenuWidthMode.AUTO, settings.menuWidthMode());
		assertEquals(AppearanceSettings.DEFAULT_MENU_WIDTH, settings.menuWidth());
	}

	@Test
	void janelaPadraoLembraUltimoEstadoESemRegistroIniciaNormal() {
		AppearanceSettings settings = new AppearanceSettings(new InMemorySettings());

		assertEquals(AppearanceSettings.WindowStartupMode.REMEMBER, settings.windowStartupMode());
		assertFalse(settings.initialWindowMaximized());
	}

	@Test
	void modosExplicitosDaJanelaSobrescrevemUltimoEstado() {
		InMemorySettings stored = new InMemorySettings();
		AppearanceSettings settings = new AppearanceSettings(stored);

		settings.rememberWindowState(true);
		settings.saveWindowStartupMode(AppearanceSettings.WindowStartupMode.NORMAL);
		assertFalse(settings.initialWindowMaximized());

		settings.rememberWindowState(false);
		settings.saveWindowStartupMode(AppearanceSettings.WindowStartupMode.MAXIMIZED);
		assertTrue(settings.initialWindowMaximized());
	}

	@Test
	void modoLembrarDaJanelaRestauraUltimoEstado() {
		InMemorySettings stored = new InMemorySettings();
		AppearanceSettings settings = new AppearanceSettings(stored);
		settings.saveWindowStartupMode(AppearanceSettings.WindowStartupMode.REMEMBER);

		settings.rememberWindowState(true);
		assertTrue(new AppearanceSettings(stored).initialWindowMaximized());
		settings.rememberWindowState(false);
		assertFalse(new AppearanceSettings(stored).initialWindowMaximized());
	}

	@Test
	void valorInvalidoDeModoDaJanelaUsaPadrao() {
		InMemorySettings stored = new InMemorySettings();
		stored.set(AppearanceSettings.NAMESPACE, AppearanceSettings.KEY_WINDOW_STARTUP_MODE, "desconhecido");

		AppearanceSettings settings = new AppearanceSettings(stored);

		assertEquals(AppearanceSettings.WindowStartupMode.REMEMBER, settings.windowStartupMode());
	}

	@Test
	void aceitaServicoNulo() {
		AppearanceSettings settings = new AppearanceSettings(null);

		settings.saveHeaderText("Teste");
		settings.saveMenuStartupMode(AppearanceSettings.MenuStartupMode.REMEMBER);
		settings.rememberMenuState(false);
		settings.saveMenuWidthMode(AppearanceSettings.MenuWidthMode.FIXED);
		settings.saveMenuWidth(300);
		settings.saveWindowStartupMode(AppearanceSettings.WindowStartupMode.MAXIMIZED);
		settings.rememberWindowState(true);

		assertEquals(AppearanceSettings.DEFAULT_HEADER_TEXT, settings.headerText());
		assertTrue(settings.initialMenuExpanded());
		assertEquals(AppearanceSettings.MenuWidthMode.AUTO, settings.menuWidthMode());
		assertEquals(AppearanceSettings.DEFAULT_MENU_WIDTH, settings.menuWidth());
		assertEquals(AppearanceSettings.WindowStartupMode.REMEMBER, settings.windowStartupMode());
		assertFalse(settings.initialWindowMaximized());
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
