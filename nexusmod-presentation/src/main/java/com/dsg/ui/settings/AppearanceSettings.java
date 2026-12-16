package com.dsg.ui.settings;

import java.awt.Dimension;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.ui.componente.CustomSideMenu;

/**
 * Fachada tipada de acesso às configurações globais de aparência do aplicativo.
 *
 * <p>Esta classe concentra a leitura e a gravação das preferências de interface na
 * persistência chave/valor representada por {@link SettingsService}, sempre no
 * namespace {@value #NAMESPACE} (a tabela {@code app_settings} do SQLite). Ela
 * cobre três grupos funcionais:</p>
 * <ul>
 *   <li><b>Cabeçalho</b>: texto exibido no topo da janela ({@link #KEY_HEADER_TEXT});</li>
 *   <li><b>Menu lateral</b>: modo de abertura na inicialização, último estado
 *       lembrado, modo de largura e largura fixa em pixels;</li>
 *   <li><b>Janela e painéis laterais</b>: estado inicial da janela e estado
 *       persistido de cada painel lateral ({@code sidePanel.*}), conforme descrito
 *       em {@code docs/arquitetura.md}.</li>
 * </ul>
 *
 * <p>Todas as leituras e gravações são tolerantes a falhas: se o
 * {@link SettingsService} for {@code null} ou lançar uma {@link RuntimeException}
 * de acesso ao banco, o método devolve um valor padrão (ou string vazia) e
 * registra um aviso no log, evitando que erros de persistência derrubem a EDT do
 * Swing. Valores textualmente inválidos nos enums ou na largura também são
 * convertidos silenciosamente para os padrões definidos nesta classe.</p>
 *
 * <p>Não há estado de Swing aqui: a aplicação concreta dos valores (aplicar tema,
 * redimensionar o menu etc.) é responsabilidade de classes como
 * {@link AppearanceSettingsSection} e {@code AppController}.</p>
 */
public final class AppearanceSettings {

	/** Logger para falhas não fatais de leitura/gravação das preferências. */
	private static final Logger log = LoggerFactory.getLogger(AppearanceSettings.class);

	/** Namespace das configurações globais da aplicação no {@link SettingsService}. */
	public static final String NAMESPACE = "system";
	/** Chave do texto exibido no cabeçalho da janela. */
	public static final String KEY_HEADER_TEXT = "appearance.header.text";
	/** Chave do modo de abertura do menu lateral na inicialização. */
	public static final String KEY_MENU_STARTUP_MODE = "appearance.menu.startupMode";
	/** Chave do último estado observado do menu lateral ({@code open}/{@code closed}). */
	public static final String KEY_MENU_LAST_STATE = "appearance.menu.lastState";
	/** Chave do modo de largura do menu lateral ({@code auto}/{@code fixed}). */
	public static final String KEY_MENU_WIDTH_MODE = "appearance.menu.widthMode";
	/** Chave da largura fixa do menu lateral em pixels. */
	public static final String KEY_MENU_WIDTH = "appearance.menu.width";
	/** Chave do modo de abertura da janela na inicialização. */
	public static final String KEY_WINDOW_STARTUP_MODE = "appearance.window.startupMode";
	/** Chave do último estado observado da janela ({@code maximized}/{@code normal}). */
	public static final String KEY_WINDOW_LAST_STATE = "appearance.window.lastState";
	/** Chave da última largura normal observada da janela em pixels. */
	public static final String KEY_WINDOW_WIDTH = "appearance.window.width";
	/** Chave da última altura normal observada da janela em pixels. */
	public static final String KEY_WINDOW_HEIGHT = "appearance.window.height";
	/** Prefixo das chaves de estado dos painéis laterais ({@code sidePanel.<id>.<campo>}). */
	public static final String KEY_SIDE_PANEL_PREFIX = "sidePanel.";
	/** Chave do identificador do painel lateral ativo. */
	public static final String KEY_SIDE_PANEL_ACTIVE = "sidePanel.active";
	/** Texto de cabeçalho padrão quando nenhum valor válido está salvo. */
	public static final String DEFAULT_HEADER_TEXT = "Cabeçalho do Aplicativo";
	/** Modo de abertura padrão do menu lateral. */
	public static final MenuStartupMode DEFAULT_MENU_STARTUP_MODE = MenuStartupMode.OPEN;
	/** Modo de largura padrão do menu lateral. */
	public static final MenuWidthMode DEFAULT_MENU_WIDTH_MODE = MenuWidthMode.AUTO;
	/** Modo de abertura padrão da janela. */
	public static final WindowStartupMode DEFAULT_WINDOW_STARTUP_MODE = WindowStartupMode.REMEMBER;
	/** Largura padrão do menu lateral, herdada de {@link CustomSideMenu}. */
	public static final int DEFAULT_MENU_WIDTH = CustomSideMenu.DEFAULT_EXPANDED_WIDTH;
	/** Largura mínima permitida para o menu lateral. */
	public static final int MIN_MENU_WIDTH = CustomSideMenu.MIN_EXPANDED_WIDTH;
	/** Largura máxima permitida para o menu lateral. */
	public static final int MAX_MENU_WIDTH = CustomSideMenu.MAX_EXPANDED_WIDTH;

	/**
	 * Modo de cálculo da largura do menu lateral.
	 *
	 * <p>O valor textual ({@link #value()}) é o persistido em
	 * {@link AppearanceSettings#KEY_MENU_WIDTH_MODE}; o nome exibido
	 * ({@link #toString()}) é usado em componentes de seleção Swing.</p>
	 */
	public enum MenuWidthMode {
		/** A largura acompanha automaticamente o conteúdo dos itens do menu. */
		AUTO("Automática (ajusta ao conteúdo)", "auto"),
		/** A largura é fixa, definida em pixels pelo usuário. */
		FIXED("Fixa", "fixed");

		/** Nome amigável exibido na interface. */
		private final String displayName;
		/** Valor estável persistido na configuração. */
		private final String value;

		/**
		 * Cria o modo de largura com rótulo de exibição e valor persistido.
		 *
		 * @param displayName texto apresentado ao usuário
		 * @param value valor técnico gravado no {@link SettingsService}
		 */
		MenuWidthMode(String displayName, String value) {
			this.displayName = displayName;
			this.value = value;
		}

		/**
		 * Devolve o valor textual persistido para este modo.
		 *
		 * @return valor estável ({@code "auto"} ou {@code "fixed"})
		 */
		public String value() {
			return value;
		}

		/**
		 * Devolve o nome amigável usado em {@code JComboBox} e afins.
		 *
		 * @return texto de exibição em português
		 */
		@Override
		public String toString() {
			return displayName;
		}

		/**
		 * Converte um valor persistido de volta para o enum, de forma tolerante.
		 *
		 * @param raw texto lido da configuração, possivelmente nulo ou inválido
		 * @return o modo correspondente ou {@link AppearanceSettings#DEFAULT_MENU_WIDTH_MODE}
		 *         quando o valor for nulo, vazio ou desconhecido
		 */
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

	/**
	 * Modo de abertura do menu lateral na inicialização da aplicação.
	 *
	 * <p>Define se o menu deve iniciar aberto, fechado ou reproduzindo o último
	 * estado salvo por {@link AppearanceSettings#rememberMenuState(boolean)}.</p>
	 */
	public enum MenuStartupMode {
		/** O menu inicia sempre aberto. */
		OPEN("Aberto", "open"),
		/** O menu inicia sempre fechado. */
		CLOSED("Fechado", "closed"),
		/** O menu inicia conforme o último estado lembrado. */
		REMEMBER("Lembrar a última ação", "remember");

		/** Nome amigável exibido na interface. */
		private final String displayName;
		/** Valor estável persistido na configuração. */
		private final String value;

		/**
		 * Cria o modo de abertura do menu com rótulo e valor persistido.
		 *
		 * @param displayName texto apresentado ao usuário
		 * @param value valor técnico gravado no {@link SettingsService}
		 */
		MenuStartupMode(String displayName, String value) {
			this.displayName = displayName;
			this.value = value;
		}

		/**
		 * Devolve o valor textual persistido para este modo.
		 *
		 * @return valor estável ({@code "open"}, {@code "closed"} ou {@code "remember"})
		 */
		public String value() {
			return value;
		}

		/**
		 * Devolve o nome amigável usado em componentes Swing de seleção.
		 *
		 * @return texto de exibição em português
		 */
		@Override
		public String toString() {
			return displayName;
		}

		/**
		 * Converte um valor persistido de volta para o enum, de forma tolerante.
		 *
		 * @param raw texto lido da configuração, possivelmente nulo ou inválido
		 * @return o modo correspondente ou {@link AppearanceSettings#DEFAULT_MENU_STARTUP_MODE}
		 *         quando o valor for nulo, vazio ou desconhecido
		 */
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

	/**
	 * Modo de abertura da janela principal na inicialização.
	 *
	 * <p>Controla se a janela nasce normal, maximizada ou reproduzindo o último
	 * estado salvo por {@link AppearanceSettings#rememberWindowState(boolean)} e o
	 * último tamanho salvo por {@link AppearanceSettings#rememberWindowSize(int, int)}.</p>
	 */
	public enum WindowStartupMode {
		/** A janela inicia em tamanho normal. */
		NORMAL("Normal", "normal"),
		/** A janela inicia maximizada. */
		MAXIMIZED("Maximizado", "maximized"),
		/** A janela inicia conforme o último estado lembrado. */
		REMEMBER("Lembrar a última vez", "remember");

		/** Nome amigável exibido na interface. */
		private final String displayName;
		/** Valor estável persistido na configuração. */
		private final String value;

		/**
		 * Cria o modo de abertura da janela com rótulo e valor persistido.
		 *
		 * @param displayName texto apresentado ao usuário
		 * @param value valor técnico gravado no {@link SettingsService}
		 */
		WindowStartupMode(String displayName, String value) {
			this.displayName = displayName;
			this.value = value;
		}

		/**
		 * Devolve o valor textual persistido para este modo.
		 *
		 * @return valor estável ({@code "normal"}, {@code "maximized"} ou {@code "remember"})
		 */
		public String value() {
			return value;
		}

		/**
		 * Devolve o nome amigável usado em componentes Swing de seleção.
		 *
		 * @return texto de exibição em português
		 */
		@Override
		public String toString() {
			return displayName;
		}

		/**
		 * Converte um valor persistido de volta para o enum, de forma tolerante.
		 *
		 * @param raw texto lido da configuração, possivelmente nulo ou inválido
		 * @return o modo correspondente ou {@link AppearanceSettings#DEFAULT_WINDOW_STARTUP_MODE}
		 *         quando o valor for nulo, vazio ou desconhecido
		 */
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

	/** Serviço de persistência chave/valor usado por todas as operações. */
	private final SettingsService settingsService;

	/**
	 * Cria a fachada de configurações de aparência.
	 *
	 * @param settingsService serviço de configurações; quando {@code null}, todas
	 *        as leituras retornam padrões e as gravações são ignoradas
	 */
	public AppearanceSettings(SettingsService settingsService) {
		this.settingsService = settingsService;
	}

	/**
	 * Lê e normaliza o texto atual do cabeçalho da aplicação.
	 *
	 * @return texto do cabeçalho; {@link #DEFAULT_HEADER_TEXT} se ausente ou em branco
	 */
	public String headerText() {
		return normalizeHeaderText(read(KEY_HEADER_TEXT));
	}

	/**
	 * Persiste um novo texto de cabeçalho após normalização.
	 *
	 * <p>Não aplica o texto na janela; quem chama (por exemplo
	 * {@link AppearanceSettingsSection}) deve atualizar o painel em seguida.</p>
	 *
	 * @param text novo texto do cabeçalho; nulo ou em branco resulta no texto padrão
	 */
	public void saveHeaderText(String text) {
		write(KEY_HEADER_TEXT, normalizeHeaderText(text));
	}

	/**
	 * Lê o modo de abertura do menu lateral configurado.
	 *
	 * @return modo configurado ou {@link #DEFAULT_MENU_STARTUP_MODE}
	 */
	public MenuStartupMode menuStartupMode() {
		return MenuStartupMode.fromValue(read(KEY_MENU_STARTUP_MODE));
	}

	/**
	 * Persiste o modo de abertura do menu lateral.
	 *
	 * @param mode modo desejado; {@code null} grava o modo padrão
	 */
	public void saveMenuStartupMode(MenuStartupMode mode) {
		write(KEY_MENU_STARTUP_MODE, (mode == null ? DEFAULT_MENU_STARTUP_MODE : mode).value());
	}

	/**
	 * Resolve se o menu lateral deve iniciar aberto na próxima execução.
	 *
	 * @return {@code true} para {@link MenuStartupMode#OPEN}, {@code false} para
	 *         {@link MenuStartupMode#CLOSED} ou o último estado lembrado no modo
	 *         {@link MenuStartupMode#REMEMBER}
	 */
	public boolean initialMenuExpanded() {
		return switch (menuStartupMode()) {
			case OPEN -> true;
			case CLOSED -> false;
			case REMEMBER -> rememberedMenuExpanded();
		};
	}

	/**
	 * Lê o último estado conhecido do menu lateral.
	 *
	 * @return {@code true} a menos que o estado salvo seja explicitamente
	 *         {@code "closed"}; ausência de valor pressupõe menu aberto
	 */
	public boolean rememberedMenuExpanded() {
		return !"closed".equalsIgnoreCase(read(KEY_MENU_LAST_STATE).trim());
	}

	/**
	 * Salva o estado atual do menu lateral para uso futuro no modo
	 * {@link MenuStartupMode#REMEMBER}.
	 *
	 * @param expanded {@code true} para aberto, {@code false} para fechado
	 */
	public void rememberMenuState(boolean expanded) {
		write(KEY_MENU_LAST_STATE, expanded ? "open" : "closed");
	}

	/**
	 * Lê o modo de abertura da janela configurado.
	 *
	 * @return modo configurado ou {@link #DEFAULT_WINDOW_STARTUP_MODE}
	 */
	public WindowStartupMode windowStartupMode() {
		return WindowStartupMode.fromValue(read(KEY_WINDOW_STARTUP_MODE));
	}

	/**
	 * Persiste o modo de abertura da janela.
	 *
	 * @param mode modo desejado; {@code null} grava o modo padrão
	 */
	public void saveWindowStartupMode(WindowStartupMode mode) {
		write(KEY_WINDOW_STARTUP_MODE, (mode == null ? DEFAULT_WINDOW_STARTUP_MODE : mode).value());
	}

	/**
	 * Resolve se a janela deve iniciar maximizada na próxima execução.
	 *
	 * @return {@code true} para {@link WindowStartupMode#MAXIMIZED}, {@code false}
	 *         para {@link WindowStartupMode#NORMAL} ou o último estado lembrado no
	 *         modo {@link WindowStartupMode#REMEMBER}
	 */
	public boolean initialWindowMaximized() {
		return switch (windowStartupMode()) {
			case NORMAL -> false;
			case MAXIMIZED -> true;
			case REMEMBER -> rememberedWindowMaximized();
		};
	}

	/**
	 * Lê o último estado conhecido de maximização da janela.
	 *
	 * @return {@code true} somente se o estado salvo for {@code "maximized"}
	 */
	public boolean rememberedWindowMaximized() {
		return "maximized".equalsIgnoreCase(read(KEY_WINDOW_LAST_STATE).trim());
	}

	/**
	 * Salva o estado atual de maximização da janela para uso futuro no modo
	 * {@link WindowStartupMode#REMEMBER}.
	 *
	 * @param maximized {@code true} para maximizada, {@code false} para normal
	 */
	public void rememberWindowState(boolean maximized) {
		write(KEY_WINDOW_LAST_STATE, maximized ? "maximized" : "normal");
	}

	/**
	 * Resolve o tamanho que a janela deve usar na próxima execução.
	 *
	 * @return o último tamanho lembrado quando o modo é
	 *         {@link WindowStartupMode#REMEMBER}; {@code null} nos demais modos
	 *         ou quando ainda não há tamanho válido salvo
	 */
	public Dimension initialWindowSize() {
		if (windowStartupMode() != WindowStartupMode.REMEMBER) {
			return null;
		}
		return rememberedWindowSize();
	}

	/**
	 * Lê o último tamanho normal conhecido da janela.
	 *
	 * @return dimensão salva ou {@code null} quando largura ou altura estão
	 *         ausentes, não são numéricas ou não são positivas
	 */
	public Dimension rememberedWindowSize() {
		int width = readPositiveInt(KEY_WINDOW_WIDTH);
		int height = readPositiveInt(KEY_WINDOW_HEIGHT);
		return width > 0 && height > 0 ? new Dimension(width, height) : null;
	}

	/**
	 * Salva o tamanho atual da janela para uso futuro no modo
	 * {@link WindowStartupMode#REMEMBER}.
	 *
	 * <p>Valores não positivos são ignorados para não corromper o estado salvo.</p>
	 *
	 * @param width largura em pixels
	 * @param height altura em pixels
	 */
	public void rememberWindowSize(int width, int height) {
		if (width <= 0 || height <= 0) {
			return;
		}
		write(KEY_WINDOW_WIDTH, String.valueOf(width));
		write(KEY_WINDOW_HEIGHT, String.valueOf(height));
	}

	/**
	 * Lê uma chave de dimensão como inteiro positivo.
	 *
	 * @param key chave a consultar
	 * @return valor positivo ou {@code 0} quando ausente, inválido ou não positivo
	 */
	private int readPositiveInt(String key) {
		String raw = read(key);
		if (raw == null || raw.isBlank()) {
			return 0;
		}
		try {
			int value = Integer.parseInt(raw.trim());
			return value > 0 ? value : 0;
		} catch (NumberFormatException ex) {
			return 0;
		}
	}

	/**
	 * Lê o modo de largura do menu lateral configurado.
	 *
	 * @return modo configurado ou {@link #DEFAULT_MENU_WIDTH_MODE}
	 */
	public MenuWidthMode menuWidthMode() {
		return MenuWidthMode.fromValue(read(KEY_MENU_WIDTH_MODE));
	}

	/**
	 * Persiste o modo de largura do menu lateral.
	 *
	 * @param mode modo desejado; {@code null} grava o modo padrão
	 */
	public void saveMenuWidthMode(MenuWidthMode mode) {
		write(KEY_MENU_WIDTH_MODE, (mode == null ? DEFAULT_MENU_WIDTH_MODE : mode).value());
	}

	/**
	 * Indica se o menu lateral deve ajustar a largura automaticamente.
	 *
	 * @return {@code true} quando o modo configurado é {@link MenuWidthMode#AUTO}
	 */
	public boolean menuWidthAuto() {
		return menuWidthMode() == MenuWidthMode.AUTO;
	}

	/**
	 * Lê e normaliza a largura fixa do menu lateral.
	 *
	 * @return largura em pixels limitada a {@link #MIN_MENU_WIDTH} e
	 *         {@link #MAX_MENU_WIDTH}; {@link #DEFAULT_MENU_WIDTH} se ausente, não
	 *         numérica ou não positiva
	 */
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

	/**
	 * Persiste a largura do menu lateral após normalização.
	 *
	 * @param width largura desejada em pixels
	 */
	public void saveMenuWidth(int width) {
		write(KEY_MENU_WIDTH, String.valueOf(normalizeMenuWidth(width)));
	}

	/**
	 * Ajusta uma largura de menu lateral aos limites válidos.
	 *
	 * @param width largura informada em pixels
	 * @return {@link #DEFAULT_MENU_WIDTH} se {@code width <= 0} ou o valor limitado
	 *         ao intervalo [{@link #MIN_MENU_WIDTH}, {@link #MAX_MENU_WIDTH}]
	 */
	public static int normalizeMenuWidth(int width) {
		if (width <= 0) {
			return DEFAULT_MENU_WIDTH;
		}
		return Math.max(MIN_MENU_WIDTH, Math.min(MAX_MENU_WIDTH, width));
	}

	/**
	 * Lê se um painel lateral estava aberto.
	 *
	 * @param id identificador do painel lateral; nulo é aceito e gera chave vazia
	 * @return {@code true} se o valor salvo for {@code "true"}
	 */
	public boolean sidePanelOpen(String id) {
		return "true".equalsIgnoreCase(read(sidePanelKey(id, "open")).trim());
	}

	/**
	 * Persiste o estado de abertura de um painel lateral.
	 *
	 * @param id identificador do painel lateral
	 * @param open {@code true} para aberto, {@code false} para fechado
	 */
	public void saveSidePanelOpen(String id, boolean open) {
		write(sidePanelKey(id, "open"), open ? "true" : "false");
	}

	/**
	 * Lê a largura salva de um painel lateral.
	 *
	 * @param id identificador do painel lateral
	 * @param defaultValue valor devolvido quando não há valor válido salvo
	 * @return largura em pixels se numérica e positiva; caso contrário
	 *         {@code defaultValue}
	 */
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

	/**
	 * Persiste a largura de um painel lateral, ignorando valores não positivos.
	 *
	 * @param id identificador do painel lateral
	 * @param width largura em pixels; valores {@code <= 0} não são gravados
	 */
	public void saveSidePanelWidth(String id, int width) {
		if (width > 0) {
			write(sidePanelKey(id, "width"), String.valueOf(width));
		}
	}

	/**
	 * Lê se um painel lateral estava colapsado.
	 *
	 * @param id identificador do painel lateral
	 * @param defaultValue valor devolvido quando nada está salvo
	 * @return {@code true} se o valor salvo for {@code "true"}, senão
	 *         {@code defaultValue} ou {@code false}
	 */
	public boolean sidePanelCollapsed(String id, boolean defaultValue) {
		String raw = read(sidePanelKey(id, "collapsed"));
		if (raw == null || raw.isBlank()) {
			return defaultValue;
		}
		return "true".equalsIgnoreCase(raw.trim());
	}

	/**
	 * Persiste o estado de colapso de um painel lateral.
	 *
	 * @param id identificador do painel lateral
	 * @param collapsed {@code true} para colapsado, {@code false} para expandido
	 */
	public void saveSidePanelCollapsed(String id, boolean collapsed) {
		write(sidePanelKey(id, "collapsed"), collapsed ? "true" : "false");
	}

	/**
	 * Lê o identificador do painel lateral ativo.
	 *
	 * @return identificador salvo (pode ser vazio) ou string vazia se ausente
	 */
	public String activeSidePanel() {
		return read(KEY_SIDE_PANEL_ACTIVE).trim();
	}

	/**
	 * Persiste o identificador do painel lateral ativo.
	 *
	 * @param id identificador do painel; {@code null} grava string vazia
	 */
	public void saveActiveSidePanel(String id) {
		write(KEY_SIDE_PANEL_ACTIVE, id == null ? "" : id);
	}

	/**
	 * Monta a chave persistida de um campo de estado de painel lateral.
	 *
	 * @param id identificador do painel lateral; {@code null} vira string vazia
	 * @param field nome do campo ({@code open}, {@code width} ou {@code collapsed})
	 * @return chave no formato {@code sidePanel.<id>.<field>}
	 */
	private static String sidePanelKey(String id, String field) {
		return KEY_SIDE_PANEL_PREFIX + (id == null ? "" : id) + "." + field;
	}

	/**
	 * Normaliza o texto do cabeçalho para exibição e persistência.
	 *
	 * @param text texto informado, possivelmente nulo ou em branco
	 * @return texto sem espaços nas pontas ou {@link #DEFAULT_HEADER_TEXT} quando
	 *         nulo/em branco
	 */
	public static String normalizeHeaderText(String text) {
		if (text == null || text.isBlank()) {
			return DEFAULT_HEADER_TEXT;
		}
		return text.trim();
	}

	/**
	 * Lê uma chave do namespace {@value #NAMESPACE} de forma tolerante a falhas.
	 *
	 * @param key chave a consultar
	 * @return valor lido ou string vazia quando não há serviço, o valor é nulo ou
	 *         ocorre uma {@link RuntimeException}
	 */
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

	/**
	 * Grava uma chave no namespace {@value #NAMESPACE} de forma tolerante a falhas.
	 *
	 * @param key chave a gravar
	 * @param value valor a persistir
	 */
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
