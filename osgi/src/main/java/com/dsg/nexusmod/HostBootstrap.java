package com.dsg.nexusmod;

import java.io.File;
import java.net.http.HttpClient;

import javax.swing.SwingUtilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.controller.AbstractEventListener;
import com.dsg.nexusmod.controller.Controller;
import com.dsg.nexusmod.database.SessionFactory;
import com.dsg.nexusmod.events.LoadMenuRequested;
import com.dsg.nexusmod.events.PluginNotificationChanged;
import com.dsg.nexusmod.model.Progress;
import com.dsg.nexusmod.osgi.CoreResourses;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.LoadPlugin;
import com.dsg.nexusmod.osgi.LoggingPluginInstallService;
import com.dsg.nexusmod.osgi.OsgiCore;
import com.dsg.nexusmod.osgi.OsgiPlugin;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginContext;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginLoader;
import com.dsg.nexusmod.osgi.PluginState;
import com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter;
import com.dsg.nexusmod.settings.SqliteSettingsService;
import com.dsg.nexusmod.theme.DefaultThemeRegistry;
import com.dsg.nexusmod.ui.ControllerPlugin;
import com.dsg.nexusmod.ui.FooterAction;
import com.dsg.nexusmod.ui.ItemMenu;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.SidePanelContributor;
import com.dsg.nexusmod.ui.ThemeContributor;
import com.dsg.nexusmod.ui.ThemeRegistry;
import com.dsg.nexusmod.updates.DefaultPluginUpdateService;
import com.dsg.nexusmod.updates.PluginArtifactValidator;
import com.dsg.nexusmod.updates.PluginBackupStore;
import com.dsg.nexusmod.updates.PluginCatalogClient;
import com.dsg.nexusmod.updates.PluginDownloader;
import com.dsg.nexusmod.updates.PluginInstaller;
import com.dsg.nexusmod.updates.PluginOperationLock;
import com.dsg.nexusmod.updates.PluginUiHooks;
import com.dsg.nexusmod.updates.PluginUpdateMaintenance;
import com.dsg.nexusmod.updates.PluginUpdatePaths;
import com.dsg.nexusmod.updates.PluginUpdateRecovery;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateSettings;
import com.dsg.ui.AppController;
import com.dsg.ui.AppUtilities;
import com.dsg.ui.EventBus;

/**
 * Composition root da aplicação. Monta e injeta os serviços em instâncias, sem
 * estado estático compartilhado.
 */
public class HostBootstrap {

	static {
		// Garante que o logback resolva ${app.home} antes de qualquer logger.
		System.setProperty("app.home", resolveAppHome().getAbsolutePath());
	}

	private static final Logger log = LoggerFactory.getLogger(HostBootstrap.class);

	private final File appHome = resolveAppHome();
	private final PluginOperationLock pluginOperationLock = new PluginOperationLock();
	private final EventBus eventBus = new EventBus();

	private SessionFactory sessionFactory;
	private com.dsg.nexusmod.osgi.Session session;
	private SettingsService settingsService;
	private ThemeRegistry themeRegistry;
	private PluginLoader pluginLoader;
	private PluginUpdateService updateService;
	private AppController app;

	private final AbstractEventListener<LoadMenuRequested> eventLoadMenu = (event) -> {
		if (app != null) {
			app.getPanel().loadMenu();
		}
	};

	public void start(String[] args) {
		File pluginDir = new File(appHome, "plugins");
		File dbDir = new File(appHome, "db");

		initServices(dbDir);

		HostEnvironment hostEnvironment = new HostEnvironment(appHome.toPath(), pluginDir.toPath(),
				new File(appHome, "staging").toPath());
		OsgiCore osgiCore = new OsgiCore(new Pf4jOSGiAdapter(settingsService, hostEnvironment));
		PluginInstallService pluginInstallService = new LoggingPluginInstallService(osgiCore);
		AppServices appServices = new AppServices(session, settingsService, themeRegistry, osgiCore,
				pluginInstallService, hostEnvironment);

		app = AppUtilities.builder()
				.eventBus(eventBus)
				.size(1124, 768).title("NexusMod").build()
				.getMain();

		app.setAppServices(osgiCore, settingsService, themeRegistry);
		registerPluginOrder(osgiCore, appServices);

		runStartupPluginMaintenance();
		loadPlugin(osgiCore, app, pluginDir);
		updateService = createUpdateService(osgiCore, pluginLoader);
		app.setAppServices(osgiCore, settingsService, themeRegistry, updateService);
		if (updateService != null) {
			updateService.start();
			Runtime.getRuntime().addShutdownHook(new Thread(this::closeUpdateService, "plugin-update-shutdown"));
		}

		// Aplica o tema salvo somente após os plugins carregarem, para que
		// temas contribuídos por plugins também possam ser reaplicados.
		app.applySavedTheme();
	}

	private void runStartupPluginMaintenance() {
		try {
			PluginUpdatePaths paths = new PluginUpdatePaths(appHome.toPath());
			PluginBackupStore backupStore = new PluginBackupStore(paths);
			PluginArtifactValidator validator = new PluginArtifactValidator();
			PluginUpdateRecovery.recover(paths, backupStore, validator);
			int backupKeep = PluginUpdateSettings.DEFAULT_BACKUP_KEEP;
			if (settingsService != null) {
				try {
					backupKeep = new PluginUpdateSettings(settingsService).backupKeep();
				} catch (RuntimeException e) {
					log.warn("Não foi possível ler plugins.backup.keep; usando valor padrão", e);
				}
			}
			new PluginUpdateMaintenance(paths, backupStore, validator).run(backupKeep);
		} catch (Throwable e) {
			log.error("Falha na recuperação/manutenção de inicialização dos plugins", e);
		}
	}

	private PluginUpdateService createUpdateService(OsgiCore osgiCore, PluginLoader loader) {
		if (settingsService == null) {
			log.warn("Serviço de atualização de plugins não iniciado: configurações indisponíveis");
			return null;
		}
		try {
			PluginUpdatePaths paths = new PluginUpdatePaths(appHome.toPath());
			PluginUpdateSettings updateSettings = new PluginUpdateSettings(settingsService);
			PluginBackupStore backupStore = new PluginBackupStore(paths);
			PluginArtifactValidator validator = new PluginArtifactValidator();
			PluginCatalogClient catalogClient = new PluginCatalogClient(updateSettings);
			HttpClient httpClient = HttpClient.newBuilder()
					.connectTimeout(PluginCatalogClient.DEFAULT_CONNECT_TIMEOUT)
					.followRedirects(HttpClient.Redirect.NEVER)
					.build();
			PluginDownloader downloader = new PluginDownloader(paths, httpClient,
					Math.toIntExact(PluginUpdateSettings.MAX_JAR_BYTES));
			PluginUiHooks uiHooks = new PluginUiHooks() {
				@Override
				public void beforeReplace(String pluginId) {
					SwingUtilities.invokeLater(() -> {
						if (app != null) {
							app.removeMenuByPlugin(pluginId);
						}
					});
				}

				@Override
				public void afterReplace(String pluginId) {
					SwingUtilities.invokeLater(() -> {
						if (app != null) {
							app.fireEvent(new LoadMenuRequested());
						}
					});
				}
			};
			PluginInstaller installer = new PluginInstaller(osgiCore, backupStore, pluginOperationLock,
					paths, validator, uiHooks, loader, updateSettings.backupKeep());
			return new DefaultPluginUpdateService(osgiCore, settingsService, paths, updateSettings,
					catalogClient, downloader, validator, installer, backupStore);
		} catch (RuntimeException e) {
			log.error("Erro ao inicializar o serviço de atualização de plugins", e);
			return null;
		}
	}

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

	private void initServices(File dbDir) {
		try {
			sessionFactory = new SessionFactory(dbDir.toPath());
			session = sessionFactory.openSession();
			settingsService = new SqliteSettingsService(session);
			themeRegistry = new DefaultThemeRegistry();
		} catch (Exception e) {
			log.error("Erro ao inicializar o banco de dados", e);
		}
	}

	private void loadPlugin(OsgiCore osgiCore, AppController app, File pluginDir) {
		try {
			if (!pluginDir.exists()) {
				pluginDir.mkdirs();
			}
			pluginLoader = new PluginLoader(osgiCore, new PluginLoader.Listener() {
				@Override
				public void onPluginInstalled(String pluginId) {
					log.trace("plugin instalado: {}", pluginId);
					app.getPanel().loadMenu();
				}

				@Override
				public void onPluginRemoved(String pluginId) {
					log.trace("plugin removido: {}", pluginId);
					app.removeMenuByPlugin(pluginId);
					app.getPanel().loadMenu();
				}
			}, pluginOperationLock);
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

	private void registerPluginOrder(OsgiCore osgiCore, AppServices services) {
		ThemeRegistry themeRegistry = services.themeRegistry();
		SettingsService settingsService = services.settingsService();

		app.registerEvent(LoadMenuRequested.class, eventLoadMenu);

		osgiCore.registerPlugin(LoadPlugin.class, (item, plugin) -> {
			if (plugin.state() != PluginState.STARTED) {
				app.fireEvent(new PluginNotificationChanged(plugin.getPluginId()));
			}
		});

		osgiCore.registerPlugin(OsgiPlugin.class, (extensionPoint, plugin) -> {
			if (extensionPoint != null) {
				extensionPoint.load(new CoreResourses(services.session(), osgiCore, plugin, settingsService,
						services.pluginInstallService(), services.hostEnvironment()));
			}
		});

		osgiCore.registerPlugin(SettingsContributor.class, (extensionPoint, plugin) -> {
			if (extensionPoint != null && settingsService != null) {
				settingsService.register(extensionPoint);
			}
		});

		osgiCore.registerPlugin(ThemeContributor.class, (extensionPoint, plugin) -> {
			if (extensionPoint != null && themeRegistry != null) {
				themeRegistry.register(extensionPoint);
			}
		});

		osgiCore.registerPlugin(ItemMenu.class, (extensionPoint, plugin) -> {
			if (extensionPoint != null) {
				PluginContext.set(plugin);
				try {
					extensionPoint.addItemMenu(app, plugin);
				} finally {
					PluginContext.clear();
				}
			}
		});

		osgiCore.registerPlugin(FooterAction.class, (extensionPoint, plugin) -> {
			if (extensionPoint != null) {
				PluginContext.set(plugin);
				try {
					app.addFooterAction(extensionPoint);
				} finally {
					PluginContext.clear();
				}
			}
		});

		osgiCore.registerPlugin(SidePanelContributor.class, (extensionPoint, plugin) -> {
			if (extensionPoint != null) {
				PluginContext.set(plugin);
				try {
					app.addSidePanel(extensionPoint);
				} finally {
					PluginContext.clear();
				}
			}
		});

		osgiCore.registerPlugin(ControllerPlugin.class, (controllerPlugin, plugin) -> {
			if (controllerPlugin != null) {
				Controller newController = controllerPlugin.newController(app, plugin);
				app.addController(newController, plugin.getPluginId());
			}
		});
	}
}
