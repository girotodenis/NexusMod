package com.dsg.ui;

import java.awt.Component;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.application.PluginManagementUseCase;
import com.dsg.nexusmod.controller.AbstractEventListener;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.OpenObservabilityRequested;
import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.nexusmod.events.PluginUnloaded;
import com.dsg.nexusmod.model.Progress;
import com.dsg.nexusmod.telemetry.TelemetryStatusProvider;
import com.dsg.nexusmod.ui.FooterActionDefinition;
import com.dsg.nexusmod.ui.HeaderContributionDefinition;
import com.dsg.nexusmod.ui.ScreenDefinition;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.SidePanelDefinition;
import com.dsg.nexusmod.ui.SidePanelMode;
import com.dsg.nexusmod.ui.TaskNotificationType;
import com.dsg.nexusmod.ui.ThemeRegistry;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.ui.componente.CustomSideMenu;
import com.dsg.ui.componente.NotificacaoEvent;
import com.dsg.ui.componente.TaskNotificationManager;
import com.dsg.ui.contract.UiAdapters;
import com.dsg.ui.lifecycle.LifecycleDispatcher;
import com.dsg.ui.observability.ObservabilityPanelController;
import com.dsg.ui.settings.AppearanceSettings;
import com.dsg.ui.settings.GlobalSettingsController;
import com.dsg.ui.theme.ThemeManager;

/**
 * Controller raiz da apresentação Swing. Implementa os contratos puros
 * {@link UiHost} e traduz definições declarativas da API em componentes Swing.
 *
 * <p>Atua como host único da aplicação: agrega as responsabilidades de menu,
 * painéis laterais e notificações, coordena o ciclo de vida das telas e painéis
 * ({@link LifecycleDispatcher}) e mantém o mapa de telas registradas por plugin
 * para permitir a remoção em massa quando um plugin é desativado ou removido.
 * Também centraliza a persistência do estado da UI por meio do
 * {@link AppearanceSettings}/{@link WindowStateStore} e a aplicação de temas
 * ({@link ThemeManager}).</p>
 *
 * <p><strong>Threads:</strong> a maioria dos métodos públicos executa alterações
 * de UI de forma síncrona na EDT com {@link #runOnEdtSync(Runnable)}, lançando
 * exceções de volta ao chamador quando necessário. Os eventos recebidos via
 * {@link EventBus} são tratados conforme o caso (alguns já chegam na EDT, o
 * evento {@link PluginUnloaded} é despachado com
 * {@link SwingUtilities#invokeLater(Runnable)}).</p>
 *
 * <p><strong>Ciclo de vida das telas:</strong> ao exibir uma tela pela primeira
 * vez executa-se {@code onInit} (controlado pelo conjunto fraco
 * {@code initialized}); a cada exibição executa-se {@code onChange}. Ao sair da
 * tela, executam-se {@code onHide}, {@code onDispose} e o {@code disposer} da
 * definição, descartando a instância. Para painéis laterais DOCKED o controller
 * é mantido ao ocultar; para OVERLAY é descartado.</p>
 *
 * <p><strong>Colaborações:</strong> {@link JPanelApp} (shell Swing),
 * {@link HostEventBus}/{@link EventBus}, {@link LifecycleDispatcher},
 * {@link TaskNotificationManager}, {@link GlobalSettingsController},
 * {@link ThemeManager} e {@link PluginManagementUseCase}.</p>
 *
 * @see UiHost
 * @see JPanelApp
 */
public class AppController implements UiHost {

	/** Identificador do painel lateral flutuante de observabilidade. */
	public static final String OBSERVABILITY_SIDE_PANEL_ID = "observability";
	/** Identificador do painel lateral flutuante de configurações globais. */
	public static final String SETTINGS_SIDE_PANEL_ID = "settings";

	private static final Logger log = LoggerFactory.getLogger(AppController.class);

	private JPanelApp panel;
	private final JFrame frame;
	private final LifecycleDispatcher lifecycle = new LifecycleDispatcher();
	private final Set<Object> initialized = Collections.synchronizedSet(
			Collections.newSetFromMap(new WeakHashMap<>()));
	private Object currentContent;
	private Object currentScreenDefinition;
	private final Map<Object, String> contentPluginIds = Collections.synchronizedMap(new WeakHashMap<>());
	private TaskNotificationManager notificationManager;
	private final WindowStateStore windowStateStore = new WindowStateStore();

	private PluginManagementUseCase pluginManagement;
	private SettingsService settingsService;
	private ThemeRegistry themeRegistry;
	private PluginUpdateService pluginUpdateService;
	private TelemetryStatusProvider telemetryStatusProvider;

	private final Map<String, ScreenDefinition> screens = new LinkedHashMap<>();
	private final Map<String, String> screenPluginIds = new HashMap<>();
	private final Map<String, Set<Object>> controllersByPlugin = new HashMap<>();

	/**
	 * Estado interno de um painel lateral registrado: o plugin de origem, a
	 * definição declarativa e as referências ao controller e ao componente criados
	 * sob demanda na primeira exibição.
	 *
	 * <p>Os campos {@code controller} e {@code component} são voláteis porque podem
	 * ser consultados por callbacks de UI enquanto são atribuídos; ainda assim, as
	 * transições de ciclo de vida ocorrem na EDT.</p>
	 */
	private static final class SidePanelRegistration {
		final String pluginId;
		final SidePanelDefinition definition;
		volatile Object controller;
		volatile JComponent component;

		/**
		 * Cria o registro de um painel lateral ainda sem controller instanciado.
		 *
		 * @param pluginId identificador do plugin dono do painel (pode ser {@code null})
		 * @param definition definição declarativa do painel lateral
		 */
		SidePanelRegistration(String pluginId, SidePanelDefinition definition) {
			this.pluginId = pluginId;
			this.definition = definition;
		}
	}

	private final Map<String, SidePanelRegistration> sidePanels = new LinkedHashMap<>();
	private final Set<String> visibleSidePanels = new HashSet<>();
	private String lastOpenSidePanelId;

	private final EventBus eventBus;

	private final AbstractEventListener<OpenSettingsRequested> eventOpenSettings = (data) -> openGlobalSettings();
	private final AbstractEventListener<OpenObservabilityRequested> eventOpenObservability = (data) ->
			toggleObservabilityPanel();
	private final AbstractEventListener<Progress> eventProgressBar = (event) -> {
		if (SwingUtilities.isEventDispatchThread()) {
			panel.updateProgress(event.getValue(), event.getMessage());
		} else {
			SwingUtilities.invokeLater(() -> panel.updateProgress(event.getValue(), event.getMessage()));
		}
	};
	private final AbstractEventListener<NotificacaoEvent> eventTask = (data) -> {
		if (notificationManager != null) {
			notificationManager.addNotification(data.getMensagem(), data.getTipo());
		}
	};

	/**
	 * Cria o controller raiz usando um {@link HostEventBus} interno como barramento
	 * de eventos.
	 *
	 * @param panel painel Swing raiz da aplicação
	 * @param frame janela principal usada para ancorar notificações e listeners de
	 *        fechamento (pode ser {@code null})
	 * @see #AppController(JPanelApp, JFrame, EventBus)
	 */
	public AppController(JPanelApp panel, JFrame frame) {
		this(panel, frame, new HostEventBus());
	}

	/**
	 * Cria o controller raiz, conecta-o ao {@link JPanelApp} e assina os eventos do
	 * aplicativo.
	 *
	 * <p>Responsabilidades de inicialização:</p>
	 * <ul>
	 *   <li>define o barramento de eventos no painel (injetando um
	 *       {@link HostEventBus} quando {@code eventBus} é nulo);</li>
	 *   <li>registra este controller como raiz do painel e instala o
	 *       {@link JPanelApp.SidePanelListener} que traduz mudanças de painel
	 *       lateral em chamadas de ciclo de vida e persistência;</li>
	 *   <li>cria o {@link TaskNotificationManager} sobre o {@code layeredPane} da
	 *       janela, se houver janela;</li>
	 *   <li>adiciona um {@code WindowAdapter} que descarta os controllers dos
	 *       painéis laterais ao fechar a janela;</li>
	 *   <li>assina no {@link EventBus} os eventos {@link Progress},
	 *       {@link NotificacaoEvent}, {@link OpenSettingsRequested},
	 *       {@link OpenObservabilityRequested} e
	 *       {@link PluginUnloaded} (este último despachado para a EDT via
	 *       {@link SwingUtilities#invokeLater(Runnable)}).</li>
	 * </ul>
	 *
	 * @param panel painel Swing raiz da aplicação
	 * @param frame janela principal (pode ser {@code null})
	 * @param eventBus barramento de eventos compartilhado (se {@code null}, cria um
	 *        {@link HostEventBus})
	 */
	public AppController(JPanelApp panel, JFrame frame, EventBus eventBus) {
		this.eventBus = eventBus == null ? new HostEventBus() : eventBus;
		this.panel = panel;
		this.frame = frame;
		this.panel.setEventBus(this.eventBus);
		this.panel.setControllerRoot(this);
		this.panel.setSidePanelListener(new JPanelApp.SidePanelListener() {
			/**
			 * Encaminha ao controller a notificação de painel lateral exibido.
			 *
			 * @param id identificador do painel exibido
			 */
			@Override
			public void onSidePanelShown(String id) {
				handleSidePanelShown(id);
			}

			/**
			 * Encaminha ao controller a notificação de painel lateral ocultado.
			 *
			 * @param id identificador do painel ocultado
			 */
			@Override
			public void onSidePanelHidden(String id) {
				handleSidePanelHidden(id);
			}

			/**
			 * Encaminha ao controller a mudança do painel lateral ativo.
			 *
			 * @param activeId id do painel ativo, ou {@code null}
			 */
			@Override
			public void onSidePanelOpenChanged(String activeId) {
				handleSidePanelOpenChanged(activeId);
			}

			/**
			 * Encaminha ao controller a mudança do estado recolhido do painel ativo.
			 *
			 * @param collapsed novo estado de recolhimento
			 */
			@Override
			public void onSidePanelCollapsedChanged(boolean collapsed) {
				handleSidePanelCollapsedChanged(collapsed);
			}

			/**
			 * Encaminha ao controller a mudança de largura de um painel lateral.
			 *
			 * @param id identificador do painel
			 * @param width nova largura em pixels
			 */
			@Override
			public void onSidePanelWidthChanged(String id, int width) {
				handleSidePanelWidthChanged(id, width);
			}
		});
		this.notificationManager = frame == null ? null : new TaskNotificationManager(frame.getLayeredPane());
		if (frame != null) {
			frame.addWindowListener(new WindowAdapter() {
				/**
				 * Descarta os controllers dos painéis laterais quando a janela começa a ser
				 * fechada, garantindo a execução dos hooks {@code onDispose}.
				 *
				 * @param e evento de fechamento da janela
				 */
				@Override
				public void windowClosing(WindowEvent e) {
					disposeSidePanelControllers();
				}
			});
		}

		this.eventBus.subscribe(Progress.class, this.eventProgressBar::handleEvent);
		this.eventBus.subscribe(NotificacaoEvent.class, this.eventTask::handleEvent);
		this.eventBus.subscribe(OpenSettingsRequested.class, this.eventOpenSettings::handleEvent);
		this.eventBus.subscribe(OpenObservabilityRequested.class, this.eventOpenObservability::handleEvent);
		this.eventBus.subscribe(PluginUnloaded.class, event -> SwingUtilities.invokeLater(
				() -> removeMenuByPlugin(event.pluginId())));
	}

	/**
	 * Retorna o painel Swing raiz gerenciado por este controller.
	 *
	 * @return o {@link JPanelApp}
	 */
	public JPanelApp getPanel() {
		return panel;
	}

	/**
	 * Injeta os serviços essenciais da aplicação (sem registro de temas nem serviço
	 * de atualização) e aplica a aparência salva.
	 *
	 * @param pluginManagement caso de uso de gerenciamento de plugins
	 * @param settingsService serviço de persistência de configurações
	 * @see #setAppServices(PluginManagementUseCase, SettingsService, ThemeRegistry, PluginUpdateService)
	 */
	public void setAppServices(PluginManagementUseCase pluginManagement, SettingsService settingsService) {
		setAppServices(pluginManagement, settingsService, null, null);
	}

	/**
	 * Injeta os serviços da aplicação incluindo o registro de temas contribuídos
	 * e aplica a aparência salva.
	 *
	 * @param pluginManagement caso de uso de gerenciamento de plugins
	 * @param settingsService serviço de persistência de configurações
	 * @param themeRegistry registro de temas contribuídos por plugins (pode ser
	 *        {@code null})
	 * @see #setAppServices(PluginManagementUseCase, SettingsService, ThemeRegistry, PluginUpdateService)
	 */
	public void setAppServices(PluginManagementUseCase pluginManagement, SettingsService settingsService,
			ThemeRegistry themeRegistry) {
		setAppServices(pluginManagement, settingsService, themeRegistry, null);
	}

	/**
	 * Injeta todos os serviços da aplicação e aplica a aparência salva assim que
	 * a injeção termina.
	 *
	 * <p>Os serviços ficam armazenados em campos e são consultados sob demanda
	 * pelo restante do controller, por exemplo ao abrir as configurações globais
	 * ou ao persistir o estado dos painéis laterais.</p>
	 *
	 * @param pluginManagement caso de uso de gerenciamento de plugins
	 * @param settingsService serviço de persistência de configurações
	 * @param themeRegistry registro de temas contribuídos por plugins (pode ser
	 *        {@code null})
	 * @param pluginUpdateService serviço de verificação de atualizações de
	 *        plugins (pode ser {@code null})
	 */
	public void setAppServices(PluginManagementUseCase pluginManagement, SettingsService settingsService,
			ThemeRegistry themeRegistry, PluginUpdateService pluginUpdateService) {
		setAppServices(pluginManagement, settingsService, themeRegistry, pluginUpdateService, null);
	}

	/**
	 * Injeta todos os serviços da aplicação incluindo provedor de status de
	 * telemetria.
	 *
	 * @param pluginManagement         caso de uso de gerenciamento de plugins
	 * @param settingsService          serviço de persistência de configurações
	 * @param themeRegistry            registro de temas (pode ser {@code null})
	 * @param pluginUpdateService      serviço de atualização (pode ser {@code null})
	 * @param telemetryStatusProvider  provedor de status de telemetria (pode ser {@code null})
	 */
	public void setAppServices(PluginManagementUseCase pluginManagement, SettingsService settingsService,
			ThemeRegistry themeRegistry, PluginUpdateService pluginUpdateService,
			TelemetryStatusProvider telemetryStatusProvider) {
		this.pluginManagement = pluginManagement;
		this.settingsService = settingsService;
		this.themeRegistry = themeRegistry;
		this.pluginUpdateService = pluginUpdateService;
		this.telemetryStatusProvider = telemetryStatusProvider;
		registerObservabilitySidePanel();
		registerSettingsSidePanel();
		applySavedAppearance();
	}

	/**
	 * Registra o painel lateral flutuante de observabilidade, uma única vez.
	 *
	 * <p>O painel usa o modo {@link SidePanelMode#OVERLAY} com o ícone de
	 * ferramentas e conteúdo criado por
	 * {@link ObservabilityPanelController}. É ignorado quando o serviço de plugins
	 * ainda não foi injetado.</p>
	 */
	private void registerObservabilitySidePanel() {
		if (pluginManagement == null || sidePanels.containsKey(OBSERVABILITY_SIDE_PANEL_ID)) {
			return;
		}
		addSidePanel(SidePanelDefinition.builder()
				.id(OBSERVABILITY_SIDE_PANEL_ID)
				.title("Observabilidade")
				.iconDescription("app:TOOLS")
				.mode(SidePanelMode.OVERLAY)
				.preferredWidth(360)
				.minWidth(280)
				.factory(() -> new ObservabilityPanelController(pluginManagement, telemetryStatusProvider))
				.build(), null);
	}

	/**
	 * Registra o painel lateral flutuante de configurações globais, uma única vez.
	 *
	 * <p>Usa o modo {@link SidePanelMode#OVERLAY} como o de observabilidade, porém
	 * mais largo para acomodar a lista de seções e os formulários. É ignorado
	 * quando o serviço de plugins ou o de configurações ainda não foram injetados.</p>
	 */
	private void registerSettingsSidePanel() {
		if (pluginManagement == null || settingsService == null
				|| sidePanels.containsKey(SETTINGS_SIDE_PANEL_ID)) {
			return;
		}
		addSidePanel(SidePanelDefinition.builder()
				.id(SETTINGS_SIDE_PANEL_ID)
				.title("Configurações")
				.iconDescription("app:SETTINGS")
				.mode(SidePanelMode.OVERLAY)
				.preferredWidth(900)
				.minWidth(520)
				.maxWidth(1600)
				.factory(() -> new GlobalSettingsController(this, pluginManagement, settingsService,
						new ThemeManager(this, settingsService, themeRegistry), pluginUpdateService))
				.build(), null);
	}

	/**
	 * Reaplica o tema salvo nas configurações e, em seguida, reaplica as demais
	 * preferências de aparência.
	 *
	 * <p>Normalmente chamado após o carregamento dos plugins, para que temas
	 * contribuídos já estejam registrados no {@link ThemeRegistry}. Não faz nada se
	 * o {@code SettingsService} ainda não foi injetado.</p>
	 */
	public void applySavedTheme() {
		if (settingsService == null) {
			return;
		}
		String themeId = settingsService.get(ThemeManager.THEME_NS, ThemeManager.THEME_KEY,
				ThemeManager.DEFAULT_THEME);
		runOnEdtSync(() -> new ThemeManager(this, settingsService, themeRegistry).apply(themeId));
		applySavedAppearance();
	}

	/**
	 * Aplica as preferências de aparência persistidas: texto do cabeçalho, modo e
	 * largura do menu lateral, estado inicial expandido/recolhido do menu, listener
	 * de persistência do toggle e estado da janela.
	 *
	 * <p>As alterações na UI são executadas de forma síncrona na EDT via
	 * {@link #runOnEdtSync(Runnable)}. Não faz nada se os serviços ou o painel
	 * ainda não estiverem disponíveis.</p>
	 */
	public void applySavedAppearance() {
		if (settingsService == null || panel == null) {
			return;
		}
		runOnEdtSync(() -> {
			AppearanceSettings appearance = new AppearanceSettings(settingsService);
			panel.setHeaderText(appearance.headerText());
			panel.configureSideMenuWidth(appearance.menuWidthAuto(), appearance.menuWidth());
			panel.setSideMenuExpanded(appearance.initialMenuExpanded());
			panel.setSideMenuToggleListener(appearance::rememberMenuState);
			windowStateStore.apply(frame, appearance);
		});
	}

	/**
	 * Alterna o painel lateral flutuante de configurações globais
	 * ({@link GlobalSettingsController}).
	 *
	 * <p>Requer que {@code pluginManagement} e {@code settingsService} já tenham
	 * sido injetados; caso contrário registra um aviso e retorna. A execução ocorre
	 * na EDT. É acionado pelo evento {@link OpenSettingsRequested} (ícone de
	 * engrenagem no rodapé).</p>
	 */
	public void openGlobalSettings() {
		if (pluginManagement == null || settingsService == null) {
			log.warn("Serviços da base ainda não inicializados");
			return;
		}
		runOnEdtSync(() -> panel.toggleSidePanel(SETTINGS_SIDE_PANEL_ID));
	}

	/**
	 * Alterna o painel lateral flutuante de observabilidade (abre se fechado,
	 * fecha se ativo).
	 *
	 * <p>Requer que {@code pluginManagement} já tenha sido injetado; caso
	 * contrário registra um aviso e retorna. A execução ocorre na EDT. É acionado
	 * pelo evento {@link OpenObservabilityRequested} (ícone de ferramentas no
	 * rodapé).</p>
	 */
	public void toggleObservabilityPanel() {
		if (pluginManagement == null) {
			log.warn("Serviços da base ainda não inicializados");
			return;
		}
		runOnEdtSync(() -> panel.toggleSidePanel(OBSERVABILITY_SIDE_PANEL_ID));
	}

	/**
	 * Registra uma tela como item de menu sem associá-la a um plugin.
	 *
	 * @param screen definição da tela a registrar
	 * @see #addMenuItem(ScreenDefinition, String)
	 */
	@Override
	public void addMenuItem(ScreenDefinition screen) {
		addMenuItem(screen, null);
	}

	/**
	 * Registra uma definição de tela na área central e cria o respectivo item no
	 * menu lateral.
	 *
	 * <p>O registro é feito na EDT. A tela é armazenada em {@code screens} e, se
	 * {@code pluginId} for informado, também em {@code screenPluginIds} e
	 * {@code contentPluginIds} para permitir remoção em massa no unload do plugin.
	 * O ícone é resolvido por {@link UiAdapters#icon(String, String)} e o clique no
	 * item chama {@link #openScreen(ScreenDefinition)}.</p>
	 *
	 * @param screen definição da tela (ignorada se nula ou sem id)
	 * @param pluginId identificador do plugin dono da tela (pode ser {@code null})
	 */
	public void addMenuItem(ScreenDefinition screen, String pluginId) {
		if (screen == null || screen.id() == null) {
			return;
		}
		runOnEdtSync(() -> {
			screens.put(screen.id(), screen);
			if (pluginId != null) {
				screenPluginIds.put(screen.id(), pluginId);
				contentPluginIds.put(screen, pluginId);
			}
			Object icon = UiAdapters.icon(screen.iconDescription(), "FileView.fileIcon");
			Runnable action = () -> openScreen(screen);
			log.debug("Registrando menu {} (plugin={})", screen.id(), pluginId);
			panel.addMenuItem(screen.group(), screen.title(), (javax.swing.Icon) icon,
					item -> action.run(), screen.order(), pluginId);
		});
	}

	/**
	 * Instancia a tela por meio de {@link ScreenDefinition#create()} e a exibe na
	 * área central, executando os hooks de ciclo de vida.
	 *
	 * <p>O {@code pluginId} associado à definição é recuperado do mapa interno.
	 * A criação e a troca de conteúdo ocorrem na EDT.</p>
	 *
	 * @param screen definição da tela a abrir (ignorada se {@code null})
	 */
	@Override
	public void openScreen(ScreenDefinition screen) {
		if (screen == null) {
			return;
		}
		runOnEdtSync(() -> {
			String pluginId = screenPluginIds.get(screen.id());
			Object controller = screen.create();
			showScreen(controller, screen, pluginId);
		});
	}

	/**
	 * Exibe um objeto de tela arbitrário (controller, {@code JComponent} ou
	 * {@code Component}) na área central, sem associação a plugin.
	 *
	 * @param screen objeto de tela a exibir (ignorado se {@code null})
	 */
	@Override
	public void showContent(Object screen) {
		if (screen == null) {
			return;
		}
		runOnEdtSync(() -> showScreen(screen, null, null));
	}

	/**
	 * Exibe um objeto de tela arbitrário associando-o a um plugin, para que seja
	 * descartado quando o plugin for removido.
	 *
	 * @param screen objeto de tela a exibir (ignorado se {@code null})
	 * @param pluginId identificador do plugin dono da tela (pode ser {@code null})
	 */
	public void showContent(Object screen, String pluginId) {
		if (screen == null) {
			return;
		}
		runOnEdtSync(() -> {
			if (pluginId != null) {
				contentPluginIds.put(screen, pluginId);
			}
			showScreen(screen, null, pluginId);
		});
	}

	/**
	 * Executa a troca de tela: descarta a tela anterior, inicializa e notifica a
	 * nova, adapta o objeto para Swing e o insere no {@link JPanelApp}.
	 *
	 * <p>Se o controller ainda não foi inicializado, dispara
	 * {@code lifecycle.init} e o registra no conjunto {@code initialized}; em
	 * seguida dispara {@code lifecycle.change} (operação executada a cada exibição).
	 * O controller passa a ser o {@code currentContent}, e a definição (quando
	 * existir) é guardada para permitir o descarte posterior. Deve rodar na
	 * EDT.</p>
	 *
	 * @param controller objeto de tela já instanciado
	 * @param definitionOverride definição de origem, ou {@code null} quando a tela
	 *        é exibida diretamente via {@link #showContent(Object)}
	 * @param pluginId plugin dono da tela (pode ser {@code null})
	 */
	private void showScreen(Object controller, ScreenDefinition definitionOverride, String pluginId) {
		if (controller == null) {
			return;
		}
		hideCurrent(controller);
		if (!initialized.contains(controller)) {
			lifecycle.init(controller, this);
			initialized.add(controller);
		}
		lifecycle.change(controller, this);
		currentContent = controller;
		currentScreenDefinition = definitionOverride;
		if (pluginId != null) {
			contentPluginIds.put(controller, pluginId);
		}
		JComponent view = UiAdapters.view(controller);
		if (view instanceof JComponent) {
			panel.showContent(view instanceof JPanel ? (JPanel) view : wrap(view));
		}
	}

	/**
	 * Envolve um componente em um {@link JPanel} simples para satisfazer APIs que
	 * exigem um painel concreto.
	 *
	 * @param component componente a embrulhar
	 * @return novo painel contendo o componente
	 */
	private static JPanel wrap(Component component) {
		JPanel holder = new JPanel();
		holder.add(component);
		return holder;
	}

	/**
	 * Finaliza a tela atualmente visível quando ela difere da próxima tela a
	 * exibir.
	 *
	 * <p>Executa {@code lifecycle.hide}, seguido de {@code lifecycle.dispose}, remove
	 * o controller do conjunto de inicializados e, se houver, chama o
	 * {@code disposer} da definição ({@link ScreenDefinition#dispose(Object)}), que
	 * fecha recursos {@link AutoCloseable}. Exceções dos hooks são capturadas e
	 * registradas em log para não impedir a navegação.</p>
	 *
	 * @param next próxima tela a ser exibida (se igual à atual, nada é feito)
	 */
	private void hideCurrent(Object next) {
		if (currentContent == null || currentContent == next) {
			return;
		}
		Object previous = currentContent;
		ScreenDefinition previousDefinition = (ScreenDefinition) currentScreenDefinition;
		currentContent = null;
		currentScreenDefinition = null;
		try {
			lifecycle.hide(previous, this);
		} catch (RuntimeException e) {
			log.error("Erro ao executar onHide de {}", previous.getClass().getSimpleName(), e);
		}
		try {
			lifecycle.dispose(previous, this);
			initialized.remove(previous);
			if (previousDefinition != null) {
				previousDefinition.dispose(previous);
			}
		} catch (RuntimeException e) {
			log.error("Erro ao descartar tela {}", previousDefinition == null ? "" : previousDefinition.id(), e);
		}
	}

	/**
	 * Descarta um controller de plugin, executando opcionalmente o {@code onHide}
	 * e sempre o {@code onDispose}, e removendo-o do conjunto de inicializados.
	 *
	 * @param controller controller a descartar
	 * @param wasVisible indica se o controller estava visível e deve receber
	 *        {@code onHide} antes do descarte
	 */
	private void disposeController(Object controller, boolean wasVisible) {
		if (wasVisible) {
			try {
				lifecycle.hide(controller, this);
			} catch (RuntimeException e) {
				log.error("Erro ao executar onHide de {}", controller.getClass().getSimpleName(), e);
			}
		}
		try {
			lifecycle.dispose(controller, this);
		} catch (RuntimeException e) {
			log.error("Erro ao executar onDispose de {}", controller.getClass().getSimpleName(), e);
		}
		initialized.remove(controller);
	}

	/**
	 * Registra um controller vinculado a um plugin e executa seu {@code onInit} na
	 * EDT, caso ainda não tenha sido inicializado.
	 *
	 * <p>O registro permite que o controller seja descartado automaticamente quando
	 * o plugin for removido (ver {@link #removeMenuByPlugin(String)}).</p>
	 *
	 * @param controller controller a registrar (ignorado se {@code null})
	 * @param pluginId identificador do plugin dono (pode ser {@code null})
	 */
	public void addController(Object controller, String pluginId) {
		if (controller == null) {
			return;
		}
		runOnEdtSync(() -> {
			if (pluginId != null) {
				controllersByPlugin.computeIfAbsent(pluginId, k -> new HashSet<>()).add(controller);
			}
			if (!initialized.contains(controller)) {
				lifecycle.init(controller, this);
				initialized.add(controller);
			}
		});
	}

	/**
	 * Remove todos os artefatos associados a um plugin: painéis laterais, ações de
	 * rodapé, itens de menu, definições de tela registradas e controllers.
	 *
	 * <p>Executado na EDT. Se o conteúdo central ou um controller do plugin estiver
	 * visível, ele é ocultado/descartado e a área central é limpa. Também é
	 * acionado pela assinatura do evento {@link PluginUnloaded}.</p>
	 *
	 * @param pluginId identificador do plugin removido (ignorado se {@code null})
	 */
	@Override
	public void removeMenuByPlugin(String pluginId) {
		if (pluginId == null) {
			return;
		}
		runOnEdtSync(() -> {
			removeSidePanelsByPlugin(pluginId);
			panel.removeHeaderContributionsByPlugin(pluginId);
			panel.removeFooterActionsByPlugin(pluginId);
			panel.removeMenuByPlugin(pluginId);
			for (Map.Entry<String, ScreenDefinition> entry : new ArrayList<>(screens.entrySet())) {
				if (pluginId.equals(screenPluginIds.get(entry.getKey()))) {
					screens.remove(entry.getKey());
					screenPluginIds.remove(entry.getKey());
					contentPluginIds.remove(entry.getValue());
				}
			}
			if (currentContent != null && pluginId.equals(contentPluginIds.get(currentContent))) {
				Object previous = currentContent;
				hideCurrent(null);
				contentPluginIds.remove(previous);
				panel.clearContent();
			}
			Set<Object> controllers = controllersByPlugin.remove(pluginId);
			if (controllers != null) {
				for (Object controller : controllers) {
					boolean wasVisible = controller == currentContent;
					if (wasVisible) {
						hideCurrent(null);
						contentPluginIds.remove(controller);
						panel.clearContent();
					}
					disposeController(controller, wasVisible);
				}
			}
		});
	}

	/**
	 * Registra uma definição de painel lateral no {@link JPanelApp} e restaura seu
	 * estado persistido (largura, recolhimento e se estava aberto).
	 *
	 * <p>Executado na EDT. Se já existir um painel com o mesmo id, ele é removido
	 * antes. A abertura inicial é restaurada apenas se o painel estava aberto nas
	 * configurações e {@link #shouldRestoreSidePanel(String, AppearanceSettings)}
	 * permitir, evitando que vários painéis persistidos reabram ao mesmo tempo. O
	 * controller do painel só é criado na primeira exibição
	 * ({@link #ensureSidePanelController(String, SidePanelRegistration)}).</p>
	 *
	 * @param definition definição declarativa do painel (ignorada se nula ou sem id)
	 * @param pluginId plugin dono do painel (pode ser {@code null})
	 */
	public void addSidePanel(SidePanelDefinition definition, String pluginId) {
		if (definition == null || definition.id() == null || definition.id().isBlank()) {
			return;
		}
		runOnEdtSync(() -> {
			String id = definition.id();
			if (sidePanels.containsKey(id)) {
				removeSidePanel(id);
			}
			sidePanels.put(id, new SidePanelRegistration(pluginId, definition));
			panel.addSidePanel(definition, pluginId, new JPanel());

			AppearanceSettings settings = appearanceSettings();
			if (settings != null) {
				int savedWidth = settings.sidePanelWidth(id, -1);
				boolean collapsed = settings.sidePanelCollapsed(id, definition.startCollapsed());
				panel.applySidePanelState(id, savedWidth > 0 ? savedWidth : null, collapsed);
				if (settings.sidePanelOpen(id) && shouldRestoreSidePanel(id, settings)) {
					panel.openSidePanel(id);
				}
			}
		});
	}

	/**
	 * Decide se um painel lateral deve ser reaberto automaticamente na
	 * inicialização.
	 *
	 * @param id identificador do painel candidato
	 * @param settings preferências de aparência correntes
	 * @return {@code true} se não há painel ativo salvo, se o painel é o ativo
	 *         salvo ou se o painel salvo não está mais registrado
	 */
	private boolean shouldRestoreSidePanel(String id, AppearanceSettings settings) {
		String active = settings.activeSidePanel();
		return active == null || active.isBlank() || active.equals(id) || !sidePanels.containsKey(active);
	}

	/**
	 * Remove um painel lateral registrado, executando o {@code onHide} do
	 * controller (se existir), removendo-o da UI e descartando o controller.
	 *
	 * <p>Executado na EDT. Também limpa {@code lastOpenSidePanelId} quando o painel
	 * removido era o último aberto.</p>
	 *
	 * @param id identificador do painel a remover (ignorado se {@code null})
	 */
	public void removeSidePanel(String id) {
		if (id == null) {
			return;
		}
		runOnEdtSync(() -> {
			SidePanelRegistration registration = sidePanels.get(id);
			if (registration == null) {
				return;
			}
			Object controller = registration.controller;
			if (controller != null) {
				visibleSidePanels.remove(id);
				try {
					lifecycle.hide(controller, this);
				} catch (RuntimeException e) {
					log.error("Erro ao executar onHide do painel lateral {}", id, e);
				}
			}
			panel.removeSidePanel(id);
			sidePanels.remove(id);
			visibleSidePanels.remove(id);
			if (id.equals(lastOpenSidePanelId)) {
				lastOpenSidePanelId = null;
			}
			if (controller != null) {
				discardSidePanelController(id, registration);
			}
		});
	}

	/**
	 * Remove todos os painéis laterais pertencentes ao plugin informado.
	 *
	 * @param pluginId identificador do plugin (ignorado se {@code null})
	 */
	public void removeSidePanelsByPlugin(String pluginId) {
		if (pluginId == null) {
			return;
		}
		runOnEdtSync(() -> {
			List<String> ids = new ArrayList<>();
			for (Map.Entry<String, SidePanelRegistration> entry : sidePanels.entrySet()) {
				if (pluginId.equals(entry.getValue().pluginId)) {
					ids.add(entry.getKey());
				}
			}
			ids.forEach(this::removeSidePanel);
		});
	}

	/**
	 * Abre (ou exibe) o painel lateral com o identificador informado, delegando ao
	 * {@link JPanelApp}. Registra um aviso se o id não estiver registrado.
	 *
	 * @param id identificador do painel a abrir
	 */
	@Override
	public void openSidePanel(String id) {
		if (id == null || !sidePanels.containsKey(id)) {
			log.warn("Painel lateral não encontrado: {}", id);
			return;
		}
		panel.openSidePanel(id);
	}

	/**
	 * Fecha o painel lateral atualmente ativo.
	 */
	@Override
	public void closeSidePanel() {
		panel.closeSidePanel();
	}

	/**
	 * Alterna o painel lateral: fecha-o se já estiver ativo ou abre-o caso
	 * contrário. Ids não registrados são ignorados.
	 *
	 * @param id identificador do painel
	 */
	@Override
	public void toggleSidePanel(String id) {
		if (id == null || !sidePanels.containsKey(id)) {
			return;
		}
		panel.toggleSidePanel(id);
	}

	/**
	 * Recolhe o painel lateral ativo, se ele for recolhível.
	 */
	@Override
	public void collapseSidePanel() {
		panel.collapseSidePanel();
	}

	/**
	 * Expande o painel lateral ativo, se estiver recolhido.
	 */
	@Override
	public void expandSidePanel() {
		panel.expandSidePanel();
	}

	/**
	 * Informa se existe um painel lateral aberto.
	 *
	 * @return {@code true} quando há um painel lateral ativo
	 */
	@Override
	public boolean isSidePanelOpen() {
		return panel.isSidePanelOpen();
	}

	/**
	 * Informa se o painel lateral ativo está recolhido.
	 *
	 * @return {@code true} quando há painel ativo e ele está recolhido
	 */
	@Override
	public boolean isSidePanelCollapsed() {
		return panel.isSidePanelCollapsed();
	}

	/**
	 * Cria um acesso às preferências de aparência sobre o {@code SettingsService},
	 * se ele estiver disponível.
	 *
	 * @return uma instância de {@link AppearanceSettings}, ou {@code null} quando o
	 *         serviço não foi injetado
	 */
	private AppearanceSettings appearanceSettings() {
		return settingsService == null ? null : new AppearanceSettings(settingsService);
	}

	/**
	 * Reação ao evento de painel lateral exibido, disparado pelo
	 * {@link JPanelApp.SidePanelListener}.
	 *
	 * <p>Garante a criação do controller na primeira exibição
	 * ({@link #ensureSidePanelController(String, SidePanelRegistration)}), executa
	 * {@code onInit} (uma única vez) e {@code onChange}, ambos na EDT. Falhas de
	 * ciclo de vida são registradas em log.</p>
	 *
	 * @param id identificador do painel exibido
	 */
	private void handleSidePanelShown(String id) {
		SidePanelRegistration registration = sidePanels.get(id);
		if (registration == null) {
			visibleSidePanels.add(id);
			return;
		}
		Object controller = ensureSidePanelController(id, registration);
		visibleSidePanels.add(id);
		if (controller == null) {
			return;
		}
		try {
			if (!initialized.contains(controller)) {
				lifecycle.init(controller, this);
				initialized.add(controller);
			}
			lifecycle.change(controller, this);
		} catch (RuntimeException e) {
			log.error("Erro ao executar lifecycle do painel lateral {}", id, e);
		}
	}

	/**
	 * Cria sob demanda o controller do painel lateral e adapta sua view para
	 * inserção na UI.
	 *
	 * <p>Se o controller já existir, ele é reaproveitado (painéis DOCKED mantêm o
	 * controller entre aberturas). Caso contrário, chama
	 * {@code definition.create()}, adapta o resultado via
	 * {@link UiAdapters#view(Object)} e entrega o painel ao {@link JPanelApp} com
	 * {@code setSidePanelContent}. Erros na criação são registrados em log e
	 * resultam em {@code null}.</p>
	 *
	 * @param id identificador do painel lateral
	 * @param registration registro interno do painel
	 * @return o controller criado ou existente, ou {@code null} em caso de falha
	 */
	private Object ensureSidePanelController(String id, SidePanelRegistration registration) {
		Object controller = registration.controller;
		if (controller != null) {
			return controller;
		}
		try {
			controller = registration.definition.create();
		} catch (RuntimeException e) {
			log.error("Erro ao criar conteúdo do painel lateral {}", id, e);
			return null;
		}
		if (controller == null) {
			return null;
		}
		registration.controller = controller;
		JComponent content = UiAdapters.view(controller);
		registration.component = content;
		panel.setSidePanelContent(id, content instanceof JPanel ? (JPanel) content : wrap(content));
		return controller;
	}

	/**
	 * Reação ao evento de painel lateral ocultado.
	 *
	 * <p>Executa {@code onHide} no controller. Para painéis no modo
	 * {@link SidePanelMode#OVERLAY}, descarta o controller
	 * ({@link #discardSidePanelController(String, SidePanelRegistration)}); para
	 * painéis DOCKED, apenas oculta, mantendo o controller para reabertura. A
	 * operação só ocorre uma vez por ocultação, conforme o conjunto
	 * {@code visibleSidePanels}.</p>
	 *
	 * @param id identificador do painel ocultado
	 */
	private void handleSidePanelHidden(String id) {
		if (!visibleSidePanels.remove(id)) {
			return;
		}
		SidePanelRegistration registration = sidePanels.get(id);
		if (registration == null || registration.controller == null) {
			return;
		}
		Object controller = registration.controller;
		try {
			lifecycle.hide(controller, this);
		} catch (RuntimeException e) {
			log.error("Erro ao executar onHide do painel lateral {}", id, e);
		}
		if (registration.definition.mode() == SidePanelMode.OVERLAY) {
			discardSidePanelController(id, registration);
		}
	}

	/**
	 * Descarta o controller de um painel lateral: executa {@code onDispose} e o
	 * {@code disposer} da definição, remove-o do conjunto de inicializados e limpa
	 * o conteúdo visual do painel.
	 *
	 * @param id identificador do painel
	 * @param registration registro interno do painel
	 */
	private void discardSidePanelController(String id, SidePanelRegistration registration) {
		Object controller = registration.controller;
		if (controller == null) {
			return;
		}
		registration.controller = null;
		registration.component = null;
		initialized.remove(controller);
		try {
			lifecycle.dispose(controller, this);
			registration.definition.dispose(controller);
		} catch (RuntimeException e) {
			log.error("Erro ao descartar painel lateral {}", id, e);
		}
		panel.setSidePanelContent(id, new JPanel());
	}

	/**
	 * Persiste a mudança do painel lateral ativo: salva {@code true} para o novo
	 * painel aberto, {@code false} para o anterior e registra o id ativo (ou string
	 * vazia ao fechar). Mantém {@code lastOpenSidePanelId} sincronizado.
	 *
	 * @param activeId id do painel ativo após a mudança, ou {@code null} se nenhum
	 */
	private void handleSidePanelOpenChanged(String activeId) {
		AppearanceSettings settings = appearanceSettings();
		String previous = lastOpenSidePanelId;
		if (settings != null) {
			if (previous != null && !previous.equals(activeId)) {
				settings.saveSidePanelOpen(previous, false);
			}
			if (activeId != null) {
				settings.saveSidePanelOpen(activeId, true);
				settings.saveActiveSidePanel(activeId);
			} else {
				settings.saveActiveSidePanel("");
			}
		}
		lastOpenSidePanelId = activeId;
	}

	/**
	 * Persiste o estado recolhido do painel lateral ativo.
	 *
	 * @param collapsed novo estado de recolhimento
	 */
	private void handleSidePanelCollapsedChanged(boolean collapsed) {
		String activeId = panel.getActiveSidePanelId();
		AppearanceSettings settings = appearanceSettings();
		if (activeId != null && settings != null) {
			settings.saveSidePanelCollapsed(activeId, collapsed);
		}
	}

	/**
	 * Persiste a nova largura de um painel lateral.
	 *
	 * @param id identificador do painel
	 * @param width largura em pixels
	 */
	private void handleSidePanelWidthChanged(String id, int width) {
		AppearanceSettings settings = appearanceSettings();
		if (settings != null) {
			settings.saveSidePanelWidth(id, width);
		}
	}

	/**
	 * Encerra todos os controllers de painéis laterais vivos ao fechar a janela:
	 * executa {@code onHide} nos visíveis e descarta todos (visíveis ou não) na
	 * EDT.
	 */
	private void disposeSidePanelControllers() {
		runOnEdtSync(() -> {
			for (String id : new HashSet<>(visibleSidePanels)) {
				SidePanelRegistration registration = sidePanels.get(id);
				if (registration != null && registration.controller != null) {
					try {
						lifecycle.hide(registration.controller, this);
					} catch (RuntimeException e) {
						log.error("Erro ao executar onHide do painel lateral {}", id, e);
					}
				}
			}
			visibleSidePanels.clear();
			for (Map.Entry<String, SidePanelRegistration> entry : sidePanels.entrySet()) {
				if (entry.getValue().controller != null) {
					discardSidePanelController(entry.getKey(), entry.getValue());
				}
			}
		});
	}

	/**
	 * Adiciona uma ação ao rodapé sem associação a plugin.
	 *
	 * @param action definição da ação de rodapé
	 * @see #addFooterAction(FooterActionDefinition, String)
	 */
	public void addFooterAction(FooterActionDefinition action) {
		addFooterAction(action, null);
	}

	/**
	 * Adiciona uma ação ao rodapé associada a um plugin, para remoção em massa no
	 * unload.
	 *
	 * @param action definição da ação de rodapé (ignorada se {@code null})
	 * @param pluginId plugin de origem (pode ser {@code null})
	 */
	public void addFooterAction(FooterActionDefinition action, String pluginId) {
		if (action == null) {
			return;
		}
		panel.addFooterAction(action, pluginId);
	}

	/**
	 * Remove do rodapé a ação com o identificador informado.
	 *
	 * @param id identificador da ação
	 */
	public void removeFooterAction(String id) {
		panel.removeFooterAction(id);
	}

	/**
	 * Remove do rodapé todas as ações pertencentes ao plugin informado.
	 *
	 * @param pluginId identificador do plugin
	 */
	public void removeFooterActionsByPlugin(String pluginId) {
		panel.removeFooterActionsByPlugin(pluginId);
	}

	/**
	 * Adiciona uma contribuição de plugin ao lado direito do cabeçalho.
	 *
	 * @param definition definição da contribuição (ignorada se {@code null})
	 * @param pluginId plugin de origem (pode ser {@code null})
	 * @see #removeHeaderContributionsByPlugin(String)
	 */
	public void addHeaderContribution(HeaderContributionDefinition definition, String pluginId) {
		if (definition == null) {
			return;
		}
		panel.addHeaderContribution(definition, pluginId);
	}

	/**
	 * Remove do cabeçalho todas as contribuições pertencentes ao plugin informado.
	 *
	 * @param pluginId identificador do plugin
	 */
	public void removeHeaderContributionsByPlugin(String pluginId) {
		panel.removeHeaderContributionsByPlugin(pluginId);
	}

	/**
	 * Solicita ao rodapé que recalcule e repinte as ações, refletindo mudanças de
	 * estado (como o valor de {@code active()}).
	 */
	@Override
	public void refreshFooterActions() {
		panel.refreshFooterActions();
	}

	/**
	 * Publica um evento no {@link EventBus} da aplicação.
	 *
	 * @param <T> tipo do evento
	 * @param event instância do evento a publicar
	 */
	public <T> void fireEvent(T event) {
		eventBus.publish(event);
	}

	/**
	 * Executa a tarefa na EDT de forma síncrona: se já estiver na EDT, executa
	 * imediatamente; caso contrário usa {@link SwingUtilities#invokeAndWait(Runnable)}
	 * e propaga exceções do thread de UI para o chamador.
	 *
	 * @param task tarefa a executar na EDT
	 * @throws IllegalStateException se o thread for interrompido durante a espera
	 *         ou se a tarefa lançar uma exceção verificada
	 * @throws RuntimeException relançada diretamente quando a tarefa lança
	 *         runtime exception
	 */
	private static void runOnEdtSync(Runnable task) {
		if (SwingUtilities.isEventDispatchThread()) {
			task.run();
			return;
		}
		try {
			SwingUtilities.invokeAndWait(task);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrompido aguardando EDT", e);
		} catch (java.lang.reflect.InvocationTargetException e) {
			Throwable cause = e.getCause();
			if (cause instanceof RuntimeException runtime) {
				throw runtime;
			}
			if (cause instanceof Error error) {
				throw error;
			}
			throw new IllegalStateException(cause);
		}
	}

	/**
	 * Exibe uma notificação ao usuário publicando um {@link NotificacaoEvent} no
	 * barramento de eventos.
	 *
	 * @param message texto da notificação
	 * @param type tipo visual da notificação
	 */
	@Override
	public void addNotification(String message, TaskNotificationType type) {
		eventBus.publish(new NotificacaoEvent(message, type));
	}

	/**
	 * Remove itens do menu lateral cujo identificador contenha o texto informado,
	 * delegando ao {@link JPanelApp}.
	 *
	 * @param itemMenu trecho identificador usado para localizar os itens
	 */
	@Override
	public void removeMenu(String itemMenu) {
		panel.removeMenu(itemMenu);
	}

	/**
	 * Retorna a janela principal associada ao controller.
	 *
	 * @return a {@link JFrame} principal (pode ser {@code null})
	 */
	public JFrame getFrame() {
		return frame;
	}

	/**
	 * Aplica um novo Look &amp; Feel a partir da classe informada, atualizando o
	 * {@code UIManager} e reconstruindo a janela via {@link JPanelApp}.
	 *
	 * @param lookAndFeel classe do Look &amp; Feel a aplicar
	 */
	public void updateAll(Class<?> lookAndFeel) {
		log.trace("{} updateAll", this.getClass().getSimpleName());
		panel.updateAll(lookAndFeel);
	}

	/**
	 * Aplica um novo Look &amp; Feel a partir de uma instância existente, atualizando
	 * o {@code UIManager} e reconstruindo a janela via {@link JPanelApp}.
	 *
	 * @param lookAndFeel instância do Look &amp; Feel a aplicar
	 */
	public void updateAll(javax.swing.LookAndFeel lookAndFeel) {
		log.trace("{} updateAll", this.getClass().getSimpleName());
		panel.updateAll(lookAndFeel);
	}
}
