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
 * Gerencia os temas (Look &amp; Feel) disponíveis na base e persiste a escolha
 * do usuário nas configurações globais.
 *
 * <p>Combina os temas nativos da biblioteca FlatLaf ({@link #THEMES}) com os
 * temas contribuídos por plugins via {@link ThemeRegistry}. A aplicação de um
 * tema instancia o {@link LookAndFeel} por reflexão (para suportar classes do
 * classloader do plugin) e delega ao {@link AppController} a atualização do
 * {@code UIManager} e a reconstrução da interface. O tema escolhido é salvo no
 * namespace {@link #THEME_NS} sob a chave {@link #THEME_KEY}.</p>
 *
 * <p>O tema salvo costuma ser reaplicado após o carregamento dos plugins, para
 * que temas contribuídos estejam registrados. Métodos de aplicação devem ser
 * chamados na EDT.</p>
 */
public class ThemeManager {

	private static final Logger log = LoggerFactory.getLogger(ThemeManager.class);

	/**
	 * Namespace do {@link SettingsService} no qual a escolha de tema é persistida
	 * (namespace {@code system}).
	 */
	public static final String THEME_NS = "system";
	/**
	 * Chave, dentro de {@link #THEME_NS}, que armazena o identificador do tema
	 * selecionado.
	 */
	public static final String THEME_KEY = "theme";
	/**
	 * Identificador do tema usado quando nenhum tema foi salvo ou o
	 * {@code SettingsService} não está disponível.
	 */
	public static final String DEFAULT_THEME = "flat-darcula";

	/**
	 * Descrição imutável de um tema disponível.
	 *
	 * @param id identificador estável usado na persistência e na lista de opções
	 * @param name nome exibido ao usuário na tela de aparência
	 * @param lookAndFeel classe de {@link LookAndFeel} que implementa o tema
	 */
	public record Theme(String id, String name, Class<? extends LookAndFeel> lookAndFeel) {
	}

	/**
	 * Temas nativos fornecidos pela biblioteca FlatLaf.
	 */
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

	/**
	 * Cria o gerenciador sem registro de temas contribuídos por plugins.
	 *
	 * @param appController controller raiz usado para aplicar o Look &amp; Feel na
	 *        interface
	 * @param settingsService serviço de persistência do tema escolhido (pode ser
	 *        {@code null})
	 */
	public ThemeManager(AppController appController, SettingsService settingsService) {
		this(appController, settingsService, null);
	}

	/**
	 * Cria o gerenciador com acesso ao registro de temas contribuídos por plugins.
	 *
	 * @param appController controller raiz usado para aplicar o Look &amp; Feel na
	 *        interface
	 * @param settingsService serviço de persistência do tema escolhido (pode ser
	 *        {@code null})
	 * @param themeRegistry registro de contribuições de tema dos plugins (pode ser
	 *        {@code null})
	 */
	public ThemeManager(AppController appController, SettingsService settingsService, ThemeRegistry themeRegistry) {
		this.appController = appController;
		this.settingsService = settingsService;
		this.themeRegistry = themeRegistry;
	}

	/**
	 * Retorna os temas nativos da base mais os temas contribuídos por plugins,
	 * mantendo a ordem de definição e ignorando contribuições inválidas ou com id
	 * repetido.
	 *
	 * @return lista de temas disponíveis (nunca nula)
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

	/**
	 * Carrega e valida a classe de {@link LookAndFeel} indicada por um
	 * {@link com.dsg.nexusmod.ui.ThemeContributor}, usando o classloader do próprio
	 * contribuidor para suportar classes carregadas pelo plugin.
	 *
	 * @param contributor contribuição de tema registrada por um plugin
	 * @return a classe validada, ou {@code null} se não puder ser carregada ou não
	 *         for um {@code LookAndFeel}
	 */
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

	/**
	 * Retorna o identificador do tema atualmente salvo nas configurações.
	 *
	 * @return o id do tema persistido, ou {@link #DEFAULT_THEME} quando não há
	 *         serviço de configurações ou valor salvo
	 */
	public String getCurrentThemeId() {
		if (settingsService == null) {
			return DEFAULT_THEME;
		}
		return settingsService.get(THEME_NS, THEME_KEY, DEFAULT_THEME);
	}

	/**
	 * Aplica o tema de identificador informado na interface Swing e persiste a
	 * escolha.
	 *
	 * <p>O tema é procurado entre os temas nativos e os contribuídos por plugins
	 * ({@link #getThemes()}). Em seguida, uma nova instância do {@link LookAndFeel}
	 * é criada via reflexão e entregue a
	 * {@link AppController#updateAll(LookAndFeel)}, que atualiza o
	 * {@code UIManager} e reconstrói a casca da janela. A persistência só ocorre
	 * se a aplicação do tema for bem-sucedida e houver {@code SettingsService}.
	 * Deve ser chamado na EDT ou por um método que faça o despacho adequado.</p>
	 *
	 * @param themeId identificador do tema a aplicar
	 */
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
