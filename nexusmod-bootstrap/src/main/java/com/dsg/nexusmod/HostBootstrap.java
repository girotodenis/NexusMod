package com.dsg.nexusmod;

import java.io.File;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.application.DefaultPluginManagementUseCase;
import com.dsg.nexusmod.application.PluginManagementUseCase;
import com.dsg.nexusmod.bootstrap.HostPluginServicesFactory;
import com.dsg.nexusmod.bootstrap.PluginLoaderFactory;
import com.dsg.nexusmod.bootstrap.StartupRecovery;
import com.dsg.nexusmod.bootstrap.UpdateServiceFactory;
import com.dsg.nexusmod.database.SessionFactory;
import com.dsg.nexusmod.di.ApplicationComposer;
import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.LoadMenuRequested;
import com.dsg.nexusmod.events.ObserverExtension;
import com.dsg.nexusmod.events.PluginNotificationChanged;
import com.dsg.nexusmod.model.Progress;
import com.dsg.nexusmod.osgi.DecoratorChain;
import com.dsg.nexusmod.osgi.ExtensionPointRegistry;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.LoadPlugin;
import com.dsg.nexusmod.osgi.OsgiCore;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginLoader;
import com.dsg.nexusmod.osgi.PluginState;
import com.dsg.nexusmod.osgi.SqlSession;
import com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter;
import com.dsg.nexusmod.settings.SqliteSettingsService;
import com.dsg.nexusmod.theme.DefaultThemeRegistry;
import com.dsg.nexusmod.ui.FooterActionProvider;
import com.dsg.nexusmod.ui.HeaderContributionProvider;
import com.dsg.nexusmod.ui.ScreenProvider;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.SidePanelProvider;
import com.dsg.nexusmod.ui.ThemeContributor;
import com.dsg.nexusmod.ui.ThemeRegistry;
import com.dsg.nexusmod.updates.PluginOperationLock;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.ui.AppController;
import com.dsg.ui.AppUtilities;
import com.dsg.ui.HostEventBus;

/**
 * Composition root da aplicação NexusMod.
 *
 * <p>Esta classe concentra a montagem de todo o grafo de dependências do host
 * sem service locator nem estado estático. A partir de {@link #start(String[])}
 * ela resolve o diretório {@code app.home}, inicializa banco SQLite e
 * configurações, cria o runtime de plugins (adaptador PF4J + fachada
 * {@link OsgiCore} + decoradores de instalação), monta a janela Swing,
 * registra serviços no {@link ApplicationComposer}, conecta os pontos de
 * extensão, executa recuperação/manutenção de atualizações, inicia o watcher
 * da pasta de plugins e o serviço de atualização online, e por fim aplica o
 * tema salvo.</p>
 *
 * <p><strong>Ciclo de vida:</strong> a instância é criada por {@link Main} e
 * deve ser usada uma única vez. O método {@code start} constrói os componentes
 * em ordem; ao final, registra um shutdown hook para fechar o serviço de
 * atualização. Alguns initialized fields internos (sessão, configurações, app)
 * permanecem em campos de instância para uso pelos hooks e callbacks.</p>
 *
 * <p><strong>Threads:</strong> a inicialização roda na thread principal
 * (main) e cria a UI Swing; o watcher de plugins e o serviço de atualização
 * operam em threads próprias/virtuais e são coordenados pelo
 * {@link PluginOperationLock}. A publicação de {@link Progress} inicial ocorre
 * na thread de bootstrap depois de um breve atraso para dar tempo ao primeiro
 * scan do watcher.</p>
 *
 * <p><strong>Tratamento de erros:</strong> a inicialização do banco e o
 * carregamento de plugins registram falhas em log sem propagar exceção,
 * tentando manter a aplicação utilizável; o serviço de atualização pode ser
 * {@code null} quando não puder ser criado.</p>
 */
public class HostBootstrap {

	private static final Logger log = LoggerFactory.getLogger(HostBootstrap.class);

	/** Diretório base da aplicação, resolvido uma vez na construção. */
	private final File appHome = resolveAppHome();

	/** Lock compartilhado entre o watcher de plugins e operações transacionais. */
	private final PluginOperationLock pluginOperationLock = new PluginOperationLock();

	/** Barramento de eventos da UI/host usado por todo o bootstrap. */
	private final HostEventBus eventBus = new HostEventBus();

	/** Container de DI leve que registra e resolve os serviços do host. */
	private final ApplicationComposer composer = new ApplicationComposer();

	private SessionFactory sessionFactory;
	private SqlSession session;
	private SettingsService settingsService;
	private ThemeRegistry themeRegistry;
	private PluginLoader pluginLoader;
	private PluginUpdateService updateService;
	private AppController app;

	/**
	 * Inicializa e conecta todos os componentes da aplicação.
	 *
	 * <p>Sequência executada: define a propriedade {@code app.home} quando
	 * ausente; inicializa banco/serviços; cria ambiente do host, registro de
	 * pontos de extensão, fábrica de serviços de plugin, adaptador PF4J,
	 * fachada OSGi e serviço de instalação decorado; constrói a janela; registra
	 * instâncias e o use-case no {@link ApplicationComposer}; configura os
	 * handlers dos pontos de extensão; executa {@link StartupRecovery}; cria o
	 * {@link PluginLoader} e o serviço de atualização (com decoradores);
	 * inicia o monitoramento da pasta de plugins; inicia o serviço de
	 * atualização e registra o shutdown hook; e aplica o tema salvo.</p>
	 *
	 * @param args argumentos recebidos de {@link Main}; atualmente não são
	 *             utilizados diretamente.
	 */
	public void start(String[] args) {
		if (System.getProperty("app.home") == null) {
			System.setProperty("app.home", appHome.getAbsolutePath());
		}
		File pluginDir = new File(appHome, "plugins");
		File dbDir = new File(appHome, "db");

		initServices(dbDir);

		HostEnvironment hostEnvironment = new HostEnvironment(appHome.toPath(), pluginDir.toPath(),
				new File(appHome, "staging").toPath());
		ExtensionPointRegistry extensionRegistry = new ExtensionPointRegistry();
		HostPluginServicesFactory servicesFactory = new HostPluginServicesFactory();

		Pf4jOSGiAdapter adapter = new Pf4jOSGiAdapter(settingsService, hostEnvironment, eventBus,
				extensionRegistry, servicesFactory);
		OsgiCore osgiCore = new OsgiCore(adapter);
		PluginInstallService realInstall = osgiCore;
		PluginInstallService pluginInstallService = DecoratorChain.wrap(realInstall);
		servicesFactory.configure(session, settingsService, pluginInstallService, hostEnvironment, eventBus);
		servicesFactory.setComposer(composer);

		app = AppUtilities.builder()
				.eventBus(eventBus)
				.size(1440, 900).title("NexusMod").build()
				.getMain();

		composer.register(eventBus)
				.register(settingsService)
				.register(themeRegistry)
				.register(hostEnvironment)
				.register(pluginInstallService)
				.register(adapter)
				.register(osgiCore)
				.registerService(DefaultPluginManagementUseCase.class)
				.register(app);
		PluginManagementUseCase pluginManagement = composer.get(PluginManagementUseCase.class);

		app.setAppServices(pluginManagement, settingsService, themeRegistry);
		configureExtensionPoints(extensionRegistry, osgiCore, settingsService, themeRegistry);

		StartupRecovery.run(appHome.toPath(), settingsService);

		pluginLoader = PluginLoaderFactory.create(osgiCore, app, pluginOperationLock);
		composer.register(pluginLoader).register(pluginOperationLock);
		updateService = UpdateServiceFactory.create(appHome.toPath(), osgiCore, settingsService,
				pluginLoader, pluginOperationLock, app, eventBus);
		if (updateService != null) {
			updateService = DecoratorChain.wrap(updateService);
		}
		servicesFactory.setPluginUpdateService(updateService);
		app.setAppServices(pluginManagement, settingsService, themeRegistry, updateService);

		loadPlugins(osgiCore, pluginDir);
		if (updateService != null) {
			updateService.start();
			Runtime.getRuntime().addShutdownHook(new Thread(this::closeUpdateService, "plugin-update-shutdown"));
		}

		app.applySavedTheme();
	}

	/**
	 * Fecha o serviço de atualização online de forma segura, limpando a
	 * referência antes do fechamento para evitar dupla finalização.
	 *
	 * <p>Executado pelo shutdown hook da JVM; é idempotente e tolerante a
	 * exceções, que são apenas registradas em log. Não lança exceções.</p>
	 */
	private void closeUpdateService() {
		PluginUpdateService service = updateService;
		updateService = null;
		if (service != null) {
			try {
				service.close();
			} catch (Exception e) {
				log.warn("Erro ao encerrar o serviço de atualização de plugins", e);
			}
		}
	}

	/**
	 * Inicializa a camada de persistência e os serviços básicos do host.
	 *
	 * <p>Cria o {@link SessionFactory} no diretório {@code db}, abre uma
	 * {@link SqlSession}, instancia o {@link SqliteSettingsService} e o
	 * {@link DefaultThemeRegistry}, e registra a sessão no
	 * {@link ApplicationComposer}. Falhas são registradas em log sem
	 * propagação, mas deixam os campos potencialmente nulos.</p>
	 *
	 * @param dbDir diretório onde o arquivo SQLite será criado/aberto.
	 */
	private void initServices(File dbDir) {
		try {
			sessionFactory = new SessionFactory(dbDir.toPath());
			session = sessionFactory.openSession();
			settingsService = new SqliteSettingsService(session);
			themeRegistry = new DefaultThemeRegistry();
			composer.register(session);
		} catch (Exception e) {
			log.error("Erro ao inicializar o banco de dados", e);
		}
	}

	/**
	 * Garante a existência da pasta de plugins, inicia o monitoramento e emite
	 * o evento inicial de progresso para a UI.
	 *
	 * <p>O {@link PluginLoader} faz um scan imediato e agenda novas varreduras
	 * a cada 2 segundos em thread virtual. Antes de publicar
	 * {@link Progress}, a thread de bootstrap dorme brevemente
	 * ({@code 50 ms}) para dar chance à primeira varredura. Se a thread for
	 * interrompida, a flag de interrupção é restaurada; outras falhas são
	 * registradas em log.</p>
	 *
	 * @param osgiCore  fachada do runtime de plugins; mantido na assinatura por
	 *                  contexto histórico, pois o carregamento é iniciado via
	 *                  {@code pluginLoader}.
	 * @param pluginDir diretório monitorado de plugins.
	 */
	private void loadPlugins(OsgiCore osgiCore, File pluginDir) {
		try {
			if (!pluginDir.exists()) {
				pluginDir.mkdirs();
			}
			pluginLoader.startMonitoring(pluginDir.getCanonicalPath());
			try {
				Thread.sleep(50);
				app.fireEvent(new Progress(0, "Bem vindo! "));
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		} catch (Exception e) {
			log.error("Erro ao carregar plugins", e);
		}
	}

	/**
	 * Resolve o diretório base {@code app.home} conforme a precedência do
	 * projeto.
	 *
	 * <p>Ordem: (1) propriedade de sistema {@code app.home}, se definida e não
	 * em branco; (2) {@code dist/target/NexusMod-app} quando existe; (3)
	 * {@code target/NexusMod-app} quando existe; (4) caso contrário, retorna o
	 * caminho padrão {@code dist/target/NexusMod-app} sem verificar existência.
	 * É um método puro sobre o ambiente (lê propriedade e sistema de
	 * arquivos).</p>
	 *
	 * @return arquivo representando o diretório da aplicação.
	 */
	private static File resolveAppHome() {
		String configured = System.getProperty("app.home");
		if (configured != null && !configured.isBlank()) {
			return new File(configured);
		}
		File fromRoot = new File("dist/target/NexusMod-app");
		if (fromRoot.isDirectory()) {
			return fromRoot;
		}
		File fromDist = new File("target/NexusMod-app");
		if (fromDist.isDirectory()) {
			return fromDist;
		}
		return fromRoot;
	}

	/**
	 * Registra os handlers de carga e descarga de todos os pontos de extensão
	 * suportados pelo host.
	 *
	 * <p>Cada handler traduz extensões do plugin em ações concretas do host:
	 * contribuições de tela ({@link ScreenProvider}) e painéis laterais
	 * ({@link SidePanelProvider}), ações de rodapé ({@link FooterActionProvider})
	 * e contribuições de cabeçalho ({@link HeaderContributionProvider}) são
	 * adicionadas ao {@link AppController} associadas ao {@code pluginId};
	 * {@link SettingsContributor} e {@link ThemeContributor} são registrados e
	 * removidos dos respectivos registros; {@link LoadPlugin} publica
	 * {@link PluginNotificationChanged} quando o plugin não está iniciado; e
	 * {@link ObserverExtension} é registrado para que observers {@code @Observer}
	 * sejam descobertos. Também assina {@link LoadMenuRequested} para recarregar
	 * o menu lateral.</p>
	 *
	 * <p>Os handlers de descarga removem menus, painéis, ações, temas e seções
	 * de configuração do plugin descarregado. São invocados pelo runtime de
	 * plugins durante carga/descarga e usam as referências capturadas
	 * ({@code app}, {@code settingsService}, {@code themeRegistry},
	 * {@code eventBus}); handlers toleram extensão/plugin nulos.</p>
	 *
	 * @param registry      registro de pontos de extensão a configurar.
	 * @param osgiCore      fachada do runtime; parâmetro mantido na assinatura
	 *                      por contexto histórico e não utilizado diretamente.
	 * @param settingsService serviço de configurações onde seções contribuídas
	 *                      são registradas/removidas; pode ser {@code null}.
	 * @param themeRegistry registro de temas onde contribuições de tema são
	 *                      inseridas/removidas; pode ser {@code null}.
	 */
	private void configureExtensionPoints(ExtensionPointRegistry registry, OsgiCore osgiCore,
			SettingsService settingsService, ThemeRegistry themeRegistry) {
		eventBus.subscribe(LoadMenuRequested.class, event -> {
			if (app != null && app.getPanel() != null) {
				app.getPanel().loadMenu();
			}
		});

		registry.register(LoadPlugin.class, (item, plugin) -> {
			if (plugin.state() != PluginState.STARTED) {
				eventBus.publish(new PluginNotificationChanged(plugin.getPluginId()));
			}
		});

		// Observadores são descobertos por @Observer em qualquer extensão carregada.
		registry.register(ObserverExtension.class, (extension, plugin) -> {
		});

		registry.register(SettingsContributor.class, (extensionPoint, plugin) -> {
			if (extensionPoint != null && settingsService != null) {
				settingsService.register(extensionPoint);
			}
		});
		registry.registerUnload(SettingsContributor.class, (extensionPoint, plugin) -> {
			if (extensionPoint != null && settingsService != null) {
				settingsService.unregister(extensionPoint);
			}
		});

		registry.register(ThemeContributor.class, (extensionPoint, plugin) -> {
			if (extensionPoint != null && themeRegistry != null) {
				themeRegistry.register(extensionPoint);
			}
		});
		registry.registerUnload(ThemeContributor.class, (extensionPoint, plugin) -> {
			if (extensionPoint != null && themeRegistry != null) {
				themeRegistry.unregister(extensionPoint);
			}
		});

		registry.register(ScreenProvider.class, (provider, plugin) -> {
			if (provider != null && app != null) {
				String pluginId = pluginId(plugin);
				provider.screens().forEach(screen -> app.addMenuItem(screen, pluginId));
			}
		});
		registry.registerUnload(ScreenProvider.class, (provider, plugin) -> {
			if (plugin != null) {
				eventBus.publish(new PluginNotificationChanged(plugin.getPluginId()));
			}
		});

		registry.register(SidePanelProvider.class, (provider, plugin) -> {
			if (provider != null && app != null) {
				String pluginId = pluginId(plugin);
				provider.sidePanels().forEach(panel -> app.addSidePanel(panel, pluginId));
			}
		});
		registry.registerUnload(SidePanelProvider.class, (provider, plugin) -> {
			if (plugin != null && app != null) {
				app.removeSidePanelsByPlugin(pluginId(plugin));
			}
		});

		registry.register(FooterActionProvider.class, (provider, plugin) -> {
			if (provider != null && app != null) {
				String pluginId = pluginId(plugin);
				provider.footerActions().forEach(action -> app.addFooterAction(action, pluginId));
			}
		});
		registry.registerUnload(FooterActionProvider.class, (provider, plugin) -> {
			if (plugin != null && app != null) {
				app.removeFooterActionsByPlugin(pluginId(plugin));
			}
		});

		registry.register(HeaderContributionProvider.class, (provider, plugin) -> {
			if (provider != null && app != null) {
				String pluginId = pluginId(plugin);
				provider.headerContributions().forEach(contribution -> app.addHeaderContribution(contribution, pluginId));
			}
		});
		registry.registerUnload(HeaderContributionProvider.class, (provider, plugin) -> {
			if (plugin != null && app != null) {
				app.removeHeaderContributionsByPlugin(pluginId(plugin));
			}
		});
	}

	/**
	 * Extrai com segurança o identificador de um plugin.
	 *
	 * @param plugin plugin consultado; pode ser {@code null}.
	 * @return o {@code pluginId} do plugin, ou {@code null} se {@code plugin}
	 *         for {@code null}.
	 */
	private static String pluginId(Plugin plugin) {
		return plugin == null ? null : plugin.getPluginId();
	}
}
