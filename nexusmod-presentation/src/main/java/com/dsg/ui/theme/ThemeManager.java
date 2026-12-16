package com.dsg.ui.theme;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.LookAndFeel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.ThemeRegistry;
import com.dsg.ui.AppController;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatDarculaLaf;
import com.formdev.flatlaf.FlatIntelliJLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.themes.FlatMacDarkLaf;
import com.formdev.flatlaf.themes.FlatMacLightLaf;

/**
 * Gerencia os temas (Look & Feel) disponíveis na base e persiste a escolha do
 * usuário nas configurações globais.
 */
public class ThemeManager {

	private static final Logger log = LoggerFactory.getLogger(ThemeManager.class);

	public static final String THEME_NS = "system";
	public static final String THEME_KEY = "theme";
	public static final String DEFAULT_THEME = "flat-darcula";

	public record Theme(String id, String name, Class<? extends LookAndFeel> lookAndFeel) {
	}

	private static final List<Theme> THEMES = List.of(
			new Theme("flat-light", "Flat Light", FlatLightLaf.class),
			new Theme("flat-dark", "Flat Dark", FlatDarkLaf.class),
			new Theme("flat-intellij", "Flat IntelliJ", FlatIntelliJLaf.class),
			new Theme("flat-darcula", "Flat Darcula", FlatDarculaLaf.class),
			new Theme("flat-mac-light", "Flat Mac Light", FlatMacLightLaf.class),
			new Theme("flat-mac-dark", "Flat Mac Dark", FlatMacDarkLaf.class));

	private final AppController appController;
	private final SettingsService settingsService;
	private final ThemeRegistry themeRegistry;

	public ThemeManager(AppController appController, SettingsService settingsService) {
		this(appController, settingsService, null);
	}

	public ThemeManager(AppController appController, SettingsService settingsService, ThemeRegistry themeRegistry) {
		this.appController = appController;
		this.settingsService = settingsService;
		this.themeRegistry = themeRegistry;
	}

	/**
	 * Retorna os temas nativos da base mais os temas contribuídos por plugins.
	 */
	public List<Theme> getThemes() {
		Map<String, Theme> themes = new LinkedHashMap<>();
		THEMES.forEach(t -> themes.put(t.id(), t));
		if (themeRegistry != null) {
			for (var contributor : themeRegistry.getContributors()) {
				Class<? extends LookAndFeel> lookAndFeel = resolveLookAndFeel(contributor);
				if (lookAndFeel != null) {
					themes.putIfAbsent(contributor.id(),
							new Theme(contributor.id(), contributor.name(), lookAndFeel));
				}
			}
		}
		return new ArrayList<>(themes.values());
	}

	@SuppressWarnings("unchecked")
	private Class<? extends LookAndFeel> resolveLookAndFeel(com.dsg.nexusmod.ui.ThemeContributor contributor) {
		try {
			Class<?> type = Class.forName(contributor.lookAndFeelClassName(), true,
					contributor.getClass().getClassLoader());
			if (LookAndFeel.class.isAssignableFrom(type)) {
				return (Class<? extends LookAndFeel>) type;
			}
			log.warn("Tema {} não aponta para um LookAndFeel válido: {}", contributor.id(),
					contributor.lookAndFeelClassName());
		} catch (ClassNotFoundException | LinkageError e) {
			log.warn("Não foi possível carregar o LookAndFeel do tema {}", contributor.id(), e);
		}
		return null;
	}

	public String getCurrentThemeId() {
		if (settingsService == null) {
			return DEFAULT_THEME;
		}
		return settingsService.get(THEME_NS, THEME_KEY, DEFAULT_THEME);
	}

	public void apply(String themeId) {
		Theme theme = getThemes().stream().filter(t -> t.id().equals(themeId)).findFirst().orElse(null);
		if (theme == null) {
			log.warn("Tema não encontrado: {}", themeId);
			return;
		}
		log.info("Aplicando tema: {}", theme.name());
		try {
			// Instancia o Look & Feel a partir do Class contribuído (funciona
			// inclusive para classes carregadas pelo classloader do plugin).
			LookAndFeel lookAndFeel = theme.lookAndFeel().getDeclaredConstructor().newInstance();
			appController.updateAll(lookAndFeel);
		} catch (Exception e) {
			log.error("Erro ao aplicar o tema {}", theme.name(), e);
			return;
		}
		if (settingsService != null) {
			settingsService.set(THEME_NS, THEME_KEY, themeId);
		}
	}
}
