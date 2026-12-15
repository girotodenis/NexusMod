package com.dsg.ui.settings;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.ui.SettingsService;

/**
 * Configurações globais de aparência: texto do cabeçalho e estado inicial do
 * menu lateral.
 */
public final class AppearanceSettings {

	private static final Logger log = LoggerFactory.getLogger(AppearanceSettings.class);

	public static final String NAMESPACE = "system";
	public static final String KEY_HEADER_TEXT = "appearance.header.text";
	public static final String KEY_MENU_STARTUP_MODE = "appearance.menu.startupMode";
	public static final String KEY_MENU_LAST_STATE = "appearance.menu.lastState";
	public static final String DEFAULT_HEADER_TEXT = "Cabeçalho do Aplicativo";
	public static final MenuStartupMode DEFAULT_MENU_STARTUP_MODE = MenuStartupMode.OPEN;

	public enum MenuStartupMode {
		OPEN("Aberto", "open"),
		CLOSED("Fechado", "closed"),
		REMEMBER("Lembrar a última ação", "remember");

		private final String displayName;
		private final String value;

		MenuStartupMode(String displayName, String value) {
			this.displayName = displayName;
			this.value = value;
		}

		public String value() {
			return value;
		}

		@Override
		public String toString() {
			return displayName;
		}

		static MenuStartupMode fromValue(String raw) {
			if (raw == null || raw.isBlank()) {
				return DEFAULT_MENU_STARTUP_MODE;
			}
			return switch (raw.trim().toLowerCase(Locale.ROOT)) {
				case "closed" -> CLOSED;
				case "remember" -> REMEMBER;
				case "open" -> OPEN;
				default -> DEFAULT_MENU_STARTUP_MODE;
			};
		}
	}

	private final SettingsService settingsService;

	public AppearanceSettings(SettingsService settingsService) {
		this.settingsService = settingsService;
	}

	public String headerText() {
		return normalizeHeaderText(read(KEY_HEADER_TEXT));
	}

	public void saveHeaderText(String text) {
		write(KEY_HEADER_TEXT, normalizeHeaderText(text));
	}

	public MenuStartupMode menuStartupMode() {
		return MenuStartupMode.fromValue(read(KEY_MENU_STARTUP_MODE));
	}

	public void saveMenuStartupMode(MenuStartupMode mode) {
		write(KEY_MENU_STARTUP_MODE, (mode == null ? DEFAULT_MENU_STARTUP_MODE : mode).value());
	}

	public boolean initialMenuExpanded() {
		return switch (menuStartupMode()) {
			case OPEN -> true;
			case CLOSED -> false;
			case REMEMBER -> rememberedMenuExpanded();
		};
	}

	public boolean rememberedMenuExpanded() {
		return !"closed".equalsIgnoreCase(read(KEY_MENU_LAST_STATE).trim());
	}

	public void rememberMenuState(boolean expanded) {
		write(KEY_MENU_LAST_STATE, expanded ? "open" : "closed");
	}

	public static String normalizeHeaderText(String text) {
		if (text == null || text.isBlank()) {
			return DEFAULT_HEADER_TEXT;
		}
		return text.trim();
	}

	private String read(String key) {
		if (settingsService == null) {
			return "";
		}
		try {
			String value = settingsService.get(NAMESPACE, key, "");
			return value == null ? "" : value;
		} catch (RuntimeException ex) {
			log.warn("Não foi possível ler a configuração de aparência {}", key, ex);
			return "";
		}
	}

	private void write(String key, String value) {
		if (settingsService == null) {
			return;
		}
		try {
			settingsService.set(NAMESPACE, key, value);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível gravar a configuração de aparência {}", key, ex);
		}
	}
}
