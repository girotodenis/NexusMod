package com.dsg.ui.settings;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.ui.componente.CustomSideMenu;

/**
 * Configurações globais de aparência: texto do cabeçalho, estado inicial e
 * largura do menu lateral.
 */
public final class AppearanceSettings {

	private static final Logger log = LoggerFactory.getLogger(AppearanceSettings.class);

	public static final String NAMESPACE = "system";
	public static final String KEY_HEADER_TEXT = "appearance.header.text";
	public static final String KEY_MENU_STARTUP_MODE = "appearance.menu.startupMode";
	public static final String KEY_MENU_LAST_STATE = "appearance.menu.lastState";
	public static final String KEY_MENU_WIDTH_MODE = "appearance.menu.widthMode";
	public static final String KEY_MENU_WIDTH = "appearance.menu.width";
	public static final String KEY_WINDOW_STARTUP_MODE = "appearance.window.startupMode";
	public static final String KEY_WINDOW_LAST_STATE = "appearance.window.lastState";
	public static final String KEY_SIDE_PANEL_PREFIX = "sidePanel.";
	public static final String KEY_SIDE_PANEL_ACTIVE = "sidePanel.active";
	public static final String DEFAULT_HEADER_TEXT = "Cabeçalho do Aplicativo";
	public static final MenuStartupMode DEFAULT_MENU_STARTUP_MODE = MenuStartupMode.OPEN;
	public static final MenuWidthMode DEFAULT_MENU_WIDTH_MODE = MenuWidthMode.AUTO;
	public static final WindowStartupMode DEFAULT_WINDOW_STARTUP_MODE = WindowStartupMode.REMEMBER;
	public static final int DEFAULT_MENU_WIDTH = CustomSideMenu.DEFAULT_EXPANDED_WIDTH;
	public static final int MIN_MENU_WIDTH = CustomSideMenu.MIN_EXPANDED_WIDTH;
	public static final int MAX_MENU_WIDTH = CustomSideMenu.MAX_EXPANDED_WIDTH;

	public enum MenuWidthMode {
		AUTO("Automática (ajusta ao conteúdo)", "auto"),
		FIXED("Fixa", "fixed");

		private final String displayName;
		private final String value;

		MenuWidthMode(String displayName, String value) {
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

		static MenuWidthMode fromValue(String raw) {
			if (raw == null || raw.isBlank()) {
				return DEFAULT_MENU_WIDTH_MODE;
			}
			return switch (raw.trim().toLowerCase(Locale.ROOT)) {
				case "fixed" -> FIXED;
				case "auto" -> AUTO;
				default -> DEFAULT_MENU_WIDTH_MODE;
			};
		}
	}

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

	public enum WindowStartupMode {
		NORMAL("Normal", "normal"),
		MAXIMIZED("Maximizado", "maximized"),
		REMEMBER("Lembrar a última vez", "remember");

		private final String displayName;
		private final String value;

		WindowStartupMode(String displayName, String value) {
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

		static WindowStartupMode fromValue(String raw) {
			if (raw == null || raw.isBlank()) {
				return DEFAULT_WINDOW_STARTUP_MODE;
			}
			return switch (raw.trim().toLowerCase(Locale.ROOT)) {
				case "normal" -> NORMAL;
				case "maximized" -> MAXIMIZED;
				case "remember" -> REMEMBER;
				default -> DEFAULT_WINDOW_STARTUP_MODE;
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

	public WindowStartupMode windowStartupMode() {
		return WindowStartupMode.fromValue(read(KEY_WINDOW_STARTUP_MODE));
	}

	public void saveWindowStartupMode(WindowStartupMode mode) {
		write(KEY_WINDOW_STARTUP_MODE, (mode == null ? DEFAULT_WINDOW_STARTUP_MODE : mode).value());
	}

	public boolean initialWindowMaximized() {
		return switch (windowStartupMode()) {
			case NORMAL -> false;
			case MAXIMIZED -> true;
			case REMEMBER -> rememberedWindowMaximized();
		};
	}

	public boolean rememberedWindowMaximized() {
		return "maximized".equalsIgnoreCase(read(KEY_WINDOW_LAST_STATE).trim());
	}

	public void rememberWindowState(boolean maximized) {
		write(KEY_WINDOW_LAST_STATE, maximized ? "maximized" : "normal");
	}

	public MenuWidthMode menuWidthMode() {
		return MenuWidthMode.fromValue(read(KEY_MENU_WIDTH_MODE));
	}

	public void saveMenuWidthMode(MenuWidthMode mode) {
		write(KEY_MENU_WIDTH_MODE, (mode == null ? DEFAULT_MENU_WIDTH_MODE : mode).value());
	}

	public boolean menuWidthAuto() {
		return menuWidthMode() == MenuWidthMode.AUTO;
	}

	public int menuWidth() {
		String raw = read(KEY_MENU_WIDTH);
		if (raw == null || raw.isBlank()) {
			return DEFAULT_MENU_WIDTH;
		}
		try {
			return normalizeMenuWidth(Integer.parseInt(raw.trim()));
		} catch (NumberFormatException ex) {
			return DEFAULT_MENU_WIDTH;
		}
	}

	public void saveMenuWidth(int width) {
		write(KEY_MENU_WIDTH, String.valueOf(normalizeMenuWidth(width)));
	}

	public static int normalizeMenuWidth(int width) {
		if (width <= 0) {
			return DEFAULT_MENU_WIDTH;
		}
		return Math.max(MIN_MENU_WIDTH, Math.min(MAX_MENU_WIDTH, width));
	}

	public boolean sidePanelOpen(String id) {
		return "true".equalsIgnoreCase(read(sidePanelKey(id, "open")).trim());
	}

	public void saveSidePanelOpen(String id, boolean open) {
		write(sidePanelKey(id, "open"), open ? "true" : "false");
	}

	public int sidePanelWidth(String id, int defaultValue) {
		String raw = read(sidePanelKey(id, "width"));
		if (raw == null || raw.isBlank()) {
			return defaultValue;
		}
		try {
			int width = Integer.parseInt(raw.trim());
			return width > 0 ? width : defaultValue;
		} catch (NumberFormatException ex) {
			return defaultValue;
		}
	}

	public void saveSidePanelWidth(String id, int width) {
		if (width > 0) {
			write(sidePanelKey(id, "width"), String.valueOf(width));
		}
	}

	public boolean sidePanelCollapsed(String id, boolean defaultValue) {
		String raw = read(sidePanelKey(id, "collapsed"));
		if (raw == null || raw.isBlank()) {
			return defaultValue;
		}
		return "true".equalsIgnoreCase(raw.trim());
	}

	public void saveSidePanelCollapsed(String id, boolean collapsed) {
		write(sidePanelKey(id, "collapsed"), collapsed ? "true" : "false");
	}

	public String activeSidePanel() {
		return read(KEY_SIDE_PANEL_ACTIVE).trim();
	}

	public void saveActiveSidePanel(String id) {
		write(KEY_SIDE_PANEL_ACTIVE, id == null ? "" : id);
	}

	private static String sidePanelKey(String id, String field) {
		return KEY_SIDE_PANEL_PREFIX + (id == null ? "" : id) + "." + field;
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
