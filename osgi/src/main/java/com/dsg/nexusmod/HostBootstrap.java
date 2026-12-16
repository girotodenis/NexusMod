package com.dsg.nexusmod;

import java.io.File;

import javax.swing.SwingUtilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.bootstrap.HostPluginServicesFactory;
import com.dsg.nexusmod.bootstrap.PluginLoaderFactory;
import com.dsg.nexusmod.bootstrap.StartupRecovery;
import com.dsg.nexusmod.bootstrap.UpdateServiceFactory;
import com.dsg.nexusmod.controller.Controller;
import com.dsg.nexusmod.controller.MenuHost;
import com.dsg.nexusmod.database.SessionFactory;
import com.dsg.nexusmod.events.LoadMenuRequested;
import com.dsg.nexusmod.events.PluginNotificationChanged;
import com.dsg.nexusmod.model.Progress;
import com.dsg.nexusmod.osgi.ExtensionPointRegistry;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.LoadPlugin;
import com.dsg.nexusmod.osgi.LoggingPluginInstallService;
import com.dsg.nexusmod.osgi.OsgiCore;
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
import com.dsg.nexusmod.updates.PluginOperationLock;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.ui.AppController;
import com.dsg.ui.AppUtilities;
import com.dsg.ui.HostEventBus;

/**
 * Composition root da aplicação. Monta e injeta os serviços em instâncias, sem
 * estado estático compartilhado.
 */
public class HostBootstrap {

	static {
		System.setProperty("app.home", resolveAppHome().getAbsolutePath());
	}

	private static final Logger log = LoggerFactory.getLogger(HostBootstrap.class);

	private final File appHome = resolveAppHome();
	private final PluginOperationLock pluginOperationLock = new PluginOperationLock();
	private final HostEventBus eventBus = new HostEventBus();

	private SessionFactory sessionFactory;
	private com.dsg.nexusmod.osgi.Session session;
	private SettingsService settingsService;
	private ThemeRegistry themeRegistry;
	private PluginLoader pluginLoader;
	private PluginUpdateService updateService;
	private AppController app;

	public void start(String[] args) {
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
		PluginInstallService pluginInstallService = new LoggingPluginInstallService(osgiCore);
		servicesFactory.configure(session, osgiCore, settingsService, pluginInstallService,
				hostEnvironment, eventBus);

		app = AppUtilities.builder()
				.eventBus(eventBus)
				.size(1124, 768).title("NexusMod").build()
				.getMain();

		app.setAppServices(osgiCore, settingsService, themeRegistry);
		configureExtensionPoints(extensionRegistry, osgiCore, settingsService, themeRegistry);

		StartupRecovery.run(appHome.toPath(), settingsService);

		pluginLoader = PluginLoaderFactory.create(osgiCore, app, pluginOperationLock);
		updateService = UpdateServiceFactory.create(appHome.toPath(), osgiCore, settingsService,
				pluginLoader, pluginOperationLock, app, eventBus);
		servicesFactory.setPluginUpdateService(updateService);
		app.setAppServices(osgiCore, settingsService, themeRegistry, updateService);

		loadPlugins(osgiCore, pluginDir);
		if (updateService != null) {
			updateService.start();
			Runtime.getRuntime().addShutdownHook(new Thread(this::closeUpdateService, "plugin-update-shutdown"));
		}

		// Aplica o tema salvo somente após os plugins carregarem, para que
		// temas contribuídos por plugins também possam ser reaplicados.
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

	/**
	 * Configuração dos pontos de extensão do host. Novos pontos podem ser
	 * registrados no {@link ExtensionPointRegistry} sem editar o {@code Main}.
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

		registry.register(ItemMenu.class, (extensionPoint, plugin) -> {
			if (extensionPoint != null) {
				PluginContext.set(plugin);
				try {
					extensionPoint.addItemMenu((MenuHost) app, plugin);
				} finally {
					PluginContext.clear();
				}
			}
		});

		registry.register(FooterAction.class, (extensionPoint, plugin) -> {
			if (extensionPoint != null) {
				PluginContext.set(plugin);
				try {
					app.addFooterAction(extensionPoint);
				} finally {
					PluginContext.clear();
				}
			}
		});

		registry.register(SidePanelContributor.class, (extensionPoint, plugin) -> {
			if (extensionPoint != null) {
				PluginContext.set(plugin);
				try {
					app.addSidePanel(extensionPoint);
				} finally {
					PluginContext.clear();
				}
			}
		});

		registry.register(ControllerPlugin.class, (controllerPlugin, plugin) -> {
			if (controllerPlugin != null) {
				Controller newController = controllerPlugin.newController((MenuHost) app, plugin);
				if (newController != null) {
					app.addController(newController, plugin.getPluginId());
				}
			}
		});
	}
}
