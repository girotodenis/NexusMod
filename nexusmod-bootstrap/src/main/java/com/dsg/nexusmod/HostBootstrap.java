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
 * Composition root da aplicação. Monta o grafo com {@link ApplicationComposer}
 * e injeta os serviços em instâncias, sem service locator ou estado estático.
 */
public class HostBootstrap {

	private static final Logger log = LoggerFactory.getLogger(HostBootstrap.class);

	private final File appHome = resolveAppHome();
	private final PluginOperationLock pluginOperationLock = new PluginOperationLock();
	private final HostEventBus eventBus = new HostEventBus();
	private final ApplicationComposer composer = new ApplicationComposer();

	private SessionFactory sessionFactory;
	private SqlSession session;
	private SettingsService settingsService;
	private ThemeRegistry themeRegistry;
	private PluginLoader pluginLoader;
	private PluginUpdateService updateService;
	private AppController app;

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
				.size(1124, 768).title("NexusMod").build()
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
			composer.register(session);
		} catch (Exception e) {
			log.error("Erro ao inicializar o banco de dados", e);
		}
	}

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
	}

	private static String pluginId(Plugin plugin) {
		return plugin == null ? null : plugin.getPluginId();
	}
}
