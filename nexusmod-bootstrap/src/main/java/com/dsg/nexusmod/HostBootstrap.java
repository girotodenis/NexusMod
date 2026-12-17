package com.dsg.nexusmod;

import java.io.File;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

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
import com.dsg.nexusmod.startup.StartupPreloadProvider;
import com.dsg.nexusmod.startup.StartupPreloadTask;
import com.dsg.nexusmod.startup.StartupProgress;
import com.dsg.nexusmod.telemetry.AuditEvents;
import com.dsg.nexusmod.telemetry.HostTelemetryMetricsSource;
import com.dsg.nexusmod.telemetry.Outcome;
import com.dsg.nexusmod.telemetry.PeriodicMetricsPublisher;
import com.dsg.nexusmod.telemetry.Severity;
import com.dsg.nexusmod.telemetry.TelemetryConfig;
import com.dsg.nexusmod.telemetry.TelemetryExporter;
import com.dsg.nexusmod.telemetry.TelemetryExporterProvider;
import com.dsg.nexusmod.telemetry.TelemetryHub;
import com.dsg.nexusmod.telemetry.TelemetryService;
import com.dsg.nexusmod.telemetry.TelemetrySettingsContributor;
import com.dsg.nexusmod.telemetry.TelemetrySettingsService;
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
import com.dsg.ui.StartupSplashScreen;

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
 * (main) enquanto a splash screen é atualizada na EDT; toda manipulação Swing
 * (construção da janela, menus, tema) é despachada para a EDT. O watcher de
 * plugins e o serviço de atualização operam em threads próprias/virtuais e são
 * coordenados pelo {@link PluginOperationLock}. A janela principal só é exibida
 * ao final, depois de plugins, tema e pré-carregamentos.</p>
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
	private TelemetryHub telemetryHub;
	private TelemetryService telemetryService;
	private PeriodicMetricsPublisher metricsPublisher;
	private AppController app;

	/** Tarefas de pré-carregamento registradas diretamente pelo host. */
	private final List<StartupPreloadTask> startupPreloadTasks = new CopyOnWriteArrayList<>();

	/** Tarefas de pré-carregamento contribuídas por plugins via extensão. */
	private final Map<StartupPreloadProvider, List<StartupPreloadTask>> providerPreloadTasks =
			Collections.synchronizedMap(new LinkedHashMap<>());

	/**
	 * Registra uma tarefa de pré-carregamento executada durante a splash screen,
	 * antes da exibição da janela principal.
	 *
	 * @param task tarefa a executar; {@code null} é ignorado
	 * @return esta instância, para encadeamento
	 */
	public HostBootstrap addStartupPreloadTask(StartupPreloadTask task) {
		if (task != null) {
			startupPreloadTasks.add(task);
		}
		return this;
	}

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
		StartupSplashScreen splash = new StartupSplashScreen();
		splash.show("Iniciando NexusMod...");
		AppUtilities appWindow = null;
		try {
			if (System.getProperty("app.home") == null) {
				System.setProperty("app.home", appHome.getAbsolutePath());
			}
			File pluginDir = new File(appHome, "plugins");
			File dbDir = new File(appHome, "db");

			progress(splash, 5, "Inicializando banco de dados...");
			initServices(dbDir);
			initTelemetry();

			HostEnvironment hostEnvironment = new HostEnvironment(appHome.toPath(), pluginDir.toPath(),
					new File(appHome, "staging").toPath());
			ExtensionPointRegistry extensionRegistry = new ExtensionPointRegistry();
			HostPluginServicesFactory servicesFactory = new HostPluginServicesFactory();

			Pf4jOSGiAdapter adapter = new Pf4jOSGiAdapter(settingsService, hostEnvironment, eventBus,
					extensionRegistry, servicesFactory);
			if (telemetryService != null) {
				adapter.setTelemetryPort(telemetryService.hostPort());
			}
			OsgiCore osgiCore = new OsgiCore(adapter);
			PluginInstallService realInstall = osgiCore;
			PluginInstallService pluginInstallService = DecoratorChain.wrap(realInstall,
					telemetryService == null ? null : telemetryService.hostPort());
			servicesFactory.configure(session, settingsService, pluginInstallService, hostEnvironment, eventBus);
			servicesFactory.setComposer(composer);
			servicesFactory.setTelemetryHub(telemetryHub);

			progress(splash, 15, "Montando interface...");
			appWindow = AppUtilities.builder()
					.eventBus(eventBus)
					.size(1440, 900).title("NexusMod")
					.showOnBuild(false)
					.build();
			app = appWindow.getMain();

			composer.register(eventBus)
					.register(settingsService)
					.register(themeRegistry)
					.register(hostEnvironment)
					.register(pluginInstallService)
					.register(adapter)
					.register(osgiCore)
					.registerService(DefaultPluginManagementUseCase.class)
					.register(app);
			if (telemetryHub != null) {
				composer.register(telemetryHub);
			}
			if (telemetryService != null) {
				composer.register(telemetryService);
			}
			PluginManagementUseCase pluginManagement = composer.get(PluginManagementUseCase.class);

			app.setAppServices(pluginManagement, settingsService, themeRegistry, null, telemetryService);
			configureExtensionPoints(extensionRegistry, osgiCore, settingsService, themeRegistry);
			if (telemetryHub != null) {
				telemetryHub.start();
			}

			progress(splash, 25, "Recuperando estado dos plugins...");
			StartupRecovery.run(appHome.toPath(), settingsService);

			pluginLoader = PluginLoaderFactory.create(osgiCore, app, pluginOperationLock);
			composer.register(pluginLoader).register(pluginOperationLock);
			updateService = UpdateServiceFactory.create(appHome.toPath(), osgiCore, settingsService,
					pluginLoader, pluginOperationLock, app, eventBus);
			if (updateService != null) {
				updateService = DecoratorChain.wrap(updateService,
						telemetryService == null ? null : telemetryService.hostPort());
			}
			servicesFactory.setPluginUpdateService(updateService);
			app.setAppServices(pluginManagement, settingsService, themeRegistry, updateService, telemetryService);

			progress(splash, 35, "Carregando plugins...");
			loadPlugins(osgiCore, pluginDir, splash);
			if (telemetryHub != null) {
				metricsPublisher = new PeriodicMetricsPublisher(telemetryHub,
						new HostTelemetryMetricsSource(telemetryHub, pluginManagement, hostEnvironment,
								Clock.systemUTC()),
						telemetryHub::config);
				metricsPublisher.start();
				emitAppAudit("APP_STARTED", "Aplicação iniciada", Outcome.SUCCESS, Severity.INFO);
			}
			if (updateService != null) {
				updateService.start();
			}
			Runtime.getRuntime().addShutdownHook(new Thread(this::closeHost, "nexusmod-shutdown"));

			progress(splash, 85, "Aplicando tema e aparência...");
			app.applySavedTheme();

			progress(splash, 90, "Executando pré-carregamento...");
			runStartupPreloadTasks(splash);

			progress(splash, 100, "Pronto!");
			appWindow.show();
			splash.close();
		} catch (RuntimeException | Error e) {
			log.error("Falha fatal na inicialização da aplicação", e);
			splash.close();
			if (appWindow != null && app != null) {
				appWindow.show();
			}
			throw e;
		} finally {
			splash.close();
		}
	}

	/**
	 * Atualiza o progresso da splash screen, ignorando mensagens nulas.
	 *
	 * @param splash  splash screen ativa
	 * @param percent percentual geral de inicialização
	 * @param message mensagem de status
	 */
	private static void progress(StartupSplashScreen splash, int percent, String message) {
		splash.update(percent, message);
	}

	/**
	 * Executa as tarefas de pré-carregamento do host e dos plugins durante a
	 * splash screen, mapeando o progresso individual de cada tarefa para o
	 * intervalo final do progresso geral.
	 *
	 * @param splash splash screen ativa
	 */
	private void runStartupPreloadTasks(StartupSplashScreen splash) {
		List<StartupPreloadTask> tasks = snapshotStartupPreloadTasks();
		if (tasks.isEmpty()) {
			return;
		}
		int total = tasks.size();
		for (int i = 0; i < total; i++) {
			StartupPreloadTask task = tasks.get(i);
			String description;
			try {
				description = task.description();
			} catch (RuntimeException e) {
				description = null;
			}
			String label = description == null || description.isBlank() ? "Pré-carregando..." : description;
			int sliceStart = 90 + (int) Math.round(i * 10.0 / total);
			int sliceEnd = 90 + (int) Math.round((i + 1) * 10.0 / total);
			splash.update(sliceStart, label);
			StartupProgress taskProgress = (percent, message) -> {
				int mapped = percent < 0 ? sliceStart
						: sliceStart + (int) Math.round(Math.min(100, Math.max(0, percent))
								* (sliceEnd - sliceStart) / 100.0);
				splash.update(mapped, message == null || message.isBlank() ? label : message);
			};
			try {
				task.run(taskProgress);
			} catch (Exception | LinkageError e) {
				log.warn("Falha na tarefa de pré-carregamento '{}'", label, e);
			}
		}
	}

	/**
	 * Monta a lista ordenada de tarefas de pré-carregamento: primeiro as
	 * registradas pelo host, depois as contribuídas por plugins.
	 *
	 * @return snapshot das tarefas a executar
	 */
	private List<StartupPreloadTask> snapshotStartupPreloadTasks() {
		List<StartupPreloadTask> tasks = new ArrayList<>(startupPreloadTasks);
		synchronized (providerPreloadTasks) {
			providerPreloadTasks.values().forEach(tasks::addAll);
		}
		return tasks;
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
	 * Monta o hub/fachada de telemetria, envolve o serviço de configurações para
	 * auditoria e registra a seção mínima de configurações do host.
	 */
	private void initTelemetry() {
		try {
			telemetryHub = new TelemetryHub(TelemetryConfig.load(settingsService), Clock.systemUTC());
			telemetryService = new TelemetryService(telemetryHub, settingsService);
			if (settingsService != null) {
				settingsService = new TelemetrySettingsService(settingsService, telemetryService.hostPort(),
						Clock.systemUTC(), telemetryService::reloadConfig);
				settingsService.register(new TelemetrySettingsContributor());
			}
		} catch (RuntimeException e) {
			log.warn("Falha ao inicializar a telemetria; subsistema seguirá desabilitado", e);
			telemetryHub = null;
			telemetryService = null;
		}
	}

	/**
	 * Publica um evento de auditoria do ciclo de vida da aplicação.
	 *
	 * @param action   ação (APP_STARTED, APP_STOPPING)
	 * @param message  mensagem descritiva
	 * @param outcome  desfecho
	 * @param severity severidade
	 */
	private void emitAppAudit(String action, String message, Outcome outcome, Severity severity) {
		if (telemetryService == null) {
			return;
		}
		try {
			AuditEvents.emit(telemetryService.hostPort(), AuditEvents.record(Clock.systemUTC(),
					AuditEvents.CATEGORY_APP, action, "app", "host", outcome, severity,
					AuditEvents.newCorrelationId(), message, Map.of()));
		} catch (Throwable t) {
			log.debug("Falha ao emitir auditoria de aplicação {}", action, t);
		}
	}

	/**
	 * Encerra os subsistemas do host de forma idempotente: serviço de atualização,
	 * coletor de métricas e hub de telemetria.
	 */
	private void closeHost() {
		closeUpdateService();
		PeriodicMetricsPublisher publisher = metricsPublisher;
		metricsPublisher = null;
		if (publisher != null) {
			try {
				publisher.close();
			} catch (RuntimeException e) {
				log.warn("Erro ao encerrar o coletor de métricas", e);
			}
		}
		emitAppAudit("APP_STOPPING", "Aplicação encerrando", Outcome.SUCCESS, Severity.INFO);
		TelemetryHub hub = telemetryHub;
		telemetryHub = null;
		if (hub != null) {
			try {
				hub.close();
			} catch (RuntimeException e) {
				log.warn("Erro ao encerrar o hub de telemetria", e);
			}
		}
	}

	/**
	 * Garante a existência da pasta de plugins, inicia o monitoramento e emite
	 * o evento inicial de progresso para a UI.
	 *
	 * <p>O {@link PluginLoader} faz um scan imediato (síncrono na thread de
	 * bootstrap) e agenda novas varreduras a cada 2 segundos em thread virtual.
	 * O avanço do scan é reportado à splash screen por meio de um
	 * {@link PluginLoader.ScanProgressListener}; ao final o menu é recarregado e
	 * o evento inicial de {@link Progress} é publicado. Falhas são registradas
	 * em log.</p>
	 *
	 * @param osgiCore  fachada do runtime de plugins; mantido na assinatura por
	 *                  contexto histórico, pois o carregamento é iniciado via
	 *                  {@code pluginLoader}.
	 * @param pluginDir diretório monitorado de plugins.
	 * @param splash    splash screen usada para reportar o avanço do carregamento.
	 */
	private void loadPlugins(OsgiCore osgiCore, File pluginDir, StartupSplashScreen splash) {
		try {
			if (!pluginDir.exists()) {
				pluginDir.mkdirs();
			}
			pluginLoader.setScanProgressListener(new PluginLoader.ScanProgressListener() {
				@Override
				public void onScanStarted(int totalJars) {
					splash.update(35, totalJars <= 0 ? "Nenhum plugin encontrado"
							: "Carregando plugins (" + totalJars + ")...");
				}

				@Override
				public void onPluginProcessed(int processed, int totalJars, String pluginId, boolean installed) {
					int percent = 35 + (totalJars <= 0 ? 0
							: (int) Math.round(processed * 45.0 / totalJars));
					String label = pluginId == null || pluginId.isBlank()
							? "Carregando plugins..."
							: (installed ? "Plugin carregado: " : "Processando plugin: ") + pluginId;
					splash.update(percent, label);
				}
			});
			pluginLoader.startMonitoring(pluginDir.getCanonicalPath());
			pluginLoader.setScanProgressListener(null);
			if (app != null && app.getPanel() != null) {
				app.getPanel().loadMenu();
			}
			app.fireEvent(new Progress(0, "Bem vindo! "));
		} catch (Exception e) {
			log.error("Erro ao carregar plugins", e);
		} finally {
			if (pluginLoader != null) {
				pluginLoader.setScanProgressListener(null);
			}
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

		registry.register(StartupPreloadProvider.class, (provider, plugin) -> {
			if (provider == null) {
				return;
			}
			List<StartupPreloadTask> tasks = new ArrayList<>();
			try {
				List<StartupPreloadTask> contributed = provider.preloadTasks();
				if (contributed != null) {
					contributed.stream().filter(java.util.Objects::nonNull).forEach(tasks::add);
				}
			} catch (RuntimeException e) {
				log.warn("Falha ao coletar pré-carregamento do plugin '{}'",
						plugin == null ? null : plugin.getPluginId(), e);
			}
			synchronized (providerPreloadTasks) {
				providerPreloadTasks.put(provider, tasks);
			}
		});
		registry.registerUnload(StartupPreloadProvider.class, (provider, plugin) -> {
			if (provider != null) {
				synchronized (providerPreloadTasks) {
					providerPreloadTasks.remove(provider);
				}
			}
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

		registry.register(TelemetryExporterProvider.class, (provider, plugin) -> {
			if (provider == null || telemetryHub == null) {
				return;
			}
			String pid = pluginId(plugin);
			try {
				TelemetryExporter exporter = provider.exporter();
				if (exporter != null) {
					telemetryHub.registerExporter(pid, exporter);
				}
			} catch (Throwable e) {
				log.warn("Falha ao registrar exportador de telemetria do plugin '{}'", pid, e);
			}
		});
		registry.registerUnload(TelemetryExporterProvider.class, (provider, plugin) -> {
			if (telemetryHub != null) {
				telemetryHub.unregisterExporter(pluginId(plugin));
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
