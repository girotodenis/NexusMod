package com.dsg.nexusmod;

import java.io.File;
import java.net.http.HttpClient;

import javax.swing.SwingUtilities;

import org.pf4j.PluginState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.controller.AbstractEventListener;
import com.dsg.nexusmod.controller.Controller;
import com.dsg.nexusmod.database.DatabaseManager;
import com.dsg.nexusmod.database.DatabaseSession;
import com.dsg.nexusmod.model.Progress;
import com.dsg.nexusmod.osgi.CoreResourses;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.LoadPlugin;
import com.dsg.nexusmod.osgi.OsgiCore;
import com.dsg.nexusmod.osgi.OsgiPlugin;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginContext;
import com.dsg.nexusmod.osgi.PluginLoader;
import com.dsg.nexusmod.osgi.PluginManagementService;
import com.dsg.nexusmod.osgi.PluginTestService;
import com.dsg.nexusmod.osgi.PluginWorkspaceService;
import com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter;
import com.dsg.nexusmod.security.AuditService;
import com.dsg.nexusmod.security.DefaultAuditService;
import com.dsg.nexusmod.security.DefaultSecretStore;
import com.dsg.nexusmod.security.DefaultToolPermissionPolicy;
import com.dsg.nexusmod.security.SecretRedactor;
import com.dsg.nexusmod.security.SecretStore;
import com.dsg.nexusmod.security.SecurityLimits;
import com.dsg.nexusmod.security.ToolPermissionPolicy;
import com.dsg.nexusmod.settings.SqliteSettingsService;
import com.dsg.nexusmod.test.DefaultPluginTestService;
import com.dsg.nexusmod.updates.DefaultPluginManagementService;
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
import com.dsg.nexusmod.workspace.DefaultPluginWorkspaceService;
import com.dsg.nexusmod.ui.ControllerPlugin;
import com.dsg.nexusmod.ui.DefaultThemeRegistry;
import com.dsg.nexusmod.ui.ItemMenu;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.ThemeContributor;
import com.dsg.nexusmod.ui.ThemeRegistry;
import com.dsg.ui.AppController;
import com.dsg.ui.AppUtilities;

public class Main {
	
	static {
		// Garante que o logback resolva ${app.home} antes de qualquer logger.
		System.setProperty("app.home", resolveAppHome().getAbsolutePath());
	}
	
	private static final Logger log = LoggerFactory.getLogger(Main.class);
	
	private static DatabaseSession SESSION;
	private static SettingsService settingsService;
	private static ThemeRegistry themeRegistry;
	private static File APP_HOME = resolveAppHome();
	private static final PluginOperationLock PLUGIN_OPERATION_LOCK = new PluginOperationLock();
	private static PluginLoader pluginLoader;
	private static PluginUpdateService updateService;
	
	static AppController app;
	
	static AbstractEventListener<Object> eventLoadMenu = (valor)->{
		app.getPanel().loadMenu();
	};
	
	public static void main(String[] args) {
		APP_HOME = resolveAppHome();
		File pluginDir = new File(APP_HOME, "plugins");
		File dbDir = new File(APP_HOME, "db");
		
		creatSessionDB(dbDir);

		HostEnvironment hostEnvironment = new HostEnvironment(APP_HOME.toPath(), pluginDir.toPath(),
				new File(APP_HOME, "staging").toPath());
		SecurityLimits securityLimits = SecurityLimits.load(settingsService);
		SecretRedactor secretRedactor = new SecretRedactor();
		SecretStore secretStore = DefaultSecretStore.forAppHome(APP_HOME.toPath());
		AuditService auditService = DefaultAuditService.forAppHome(APP_HOME.toPath(), securityLimits, secretRedactor);
		ToolPermissionPolicy permissionPolicy = new DefaultToolPermissionPolicy(hostEnvironment);
		OsgiCore osgiCore = new OsgiCore(new Pf4jOSGiAdapter(settingsService, hostEnvironment));

		app = AppUtilities.builder()
				//.lookAndFeel(FlatDarculaLaf.class)
				.size(1124, 768).title("NexusMod").build()
				.getMain();

		app.setAppServices(osgiCore, settingsService, themeRegistry);
		PluginWorkspaceService pluginWorkspaceService = new DefaultPluginWorkspaceService(hostEnvironment, osgiCore,
				permissionPolicy);
		PluginUpdatePaths updatePaths = new PluginUpdatePaths(APP_HOME.toPath());
		PluginArtifactValidator artifactValidator = new PluginArtifactValidator();
		PluginUiHooks uiHooks = createUiHooks();
		pluginLoader = createPluginLoader(osgiCore, app);
		PluginManagementService pluginManagementService = new DefaultPluginManagementService(
				osgiCore, osgiCore, PLUGIN_OPERATION_LOCK, updatePaths, artifactValidator, uiHooks,
				pluginLoader, settingsService, themeRegistry);
		PluginTestService pluginTestService = new DefaultPluginTestService(
				osgiCore, pluginManagementService, PLUGIN_OPERATION_LOCK);
		registerPluginOrder(osgiCore, app, hostEnvironment, pluginWorkspaceService,
				pluginManagementService, pluginTestService, secretStore, auditService, permissionPolicy,
				securityLimits);
		
		runStartupPluginMaintenance();
		startPluginLoader(pluginLoader, pluginDir);
		updateService = createUpdateService(osgiCore, pluginLoader, updatePaths, artifactValidator, uiHooks);
		app.setAppServices(osgiCore, settingsService, themeRegistry, updateService);
		if (updateService != null) {
			updateService.start();
			Runtime.getRuntime().addShutdownHook(new Thread(Main::closeUpdateService, "plugin-update-shutdown"));
		}
		
		// Aplica o tema salvo somente após os plugins carregarem, para que
		// temas contribuídos por plugins também possam ser reaplicados.
		app.applySavedTheme();
		
	}

	private static void runStartupPluginMaintenance() {
		try {
			PluginUpdatePaths paths = new PluginUpdatePaths(APP_HOME.toPath());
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

	private static PluginUiHooks createUiHooks() {
		return new PluginUiHooks() {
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
						app.fireEvent("app.loadMenu", true);
					}
				});
			}
		};
	}

	private static PluginUpdateService createUpdateService(OsgiCore osgiCore, PluginLoader loader,
			PluginUpdatePaths paths, PluginArtifactValidator validator, PluginUiHooks uiHooks) {
		if (settingsService == null) {
			log.warn("Serviço de atualização de plugins não iniciado: configurações indisponíveis");
			return null;
		}
		try {
			PluginUpdateSettings updateSettings = new PluginUpdateSettings(settingsService);
			PluginBackupStore backupStore = new PluginBackupStore(paths);
			PluginCatalogClient catalogClient = new PluginCatalogClient(updateSettings);
			HttpClient httpClient = HttpClient.newBuilder()
					.connectTimeout(PluginCatalogClient.DEFAULT_CONNECT_TIMEOUT)
					.followRedirects(HttpClient.Redirect.NEVER)
					.build();
			PluginDownloader downloader = new PluginDownloader(paths, httpClient,
					Math.toIntExact(PluginUpdateSettings.MAX_JAR_BYTES));
			PluginInstaller installer = new PluginInstaller(osgiCore, backupStore, PLUGIN_OPERATION_LOCK,
					paths, validator, uiHooks, loader, updateSettings.backupKeep());
			return new DefaultPluginUpdateService(osgiCore, settingsService, paths, updateSettings,
					catalogClient, downloader, validator, installer, backupStore);
		} catch (RuntimeException e) {
			log.error("Erro ao inicializar o serviço de atualização de plugins", e);
			return null;
		}
	}

	private static void closeUpdateService() {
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

	private static void creatSessionDB(File dbDir) {
		try {
			if(!dbDir.exists()) {
				dbDir.mkdirs();
			}
			String dbURL = String.format("jdbc:sqlite:%s/%s", dbDir.getCanonicalPath(), "app.db");
			DatabaseManager.initialize(dbURL);
			SESSION = new DatabaseSession();
			settingsService = new SqliteSettingsService(SESSION);
			themeRegistry = new DefaultThemeRegistry();
		} catch (Exception e) {
			log.error("Erro ao inicializar o banco de dados", e);
		}
	}

	private static PluginLoader createPluginLoader(OsgiCore osgiCore, AppController app) {
		return new PluginLoader(osgiCore, new PluginLoader.Listener() {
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
		}, PLUGIN_OPERATION_LOCK);
	}

	private static void startPluginLoader(PluginLoader loader, File pluginDir) {
		try {
    		if(!pluginDir.exists()) {
    			pluginDir.mkdirs();
    		}
    		loader.startMonitoring(pluginDir.getCanonicalPath());
    		
    		try {
    			Thread.sleep(50);
    			app.fireEvent(new Progress(0,"Bem vindo! ") );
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

	private static void registerPluginOrder(OsgiCore osgiCore, AppController app, HostEnvironment hostEnvironment,
			PluginWorkspaceService pluginWorkspaceService, PluginManagementService pluginManagementService,
			PluginTestService pluginTestService, SecretStore secretStore, AuditService auditService,
			ToolPermissionPolicy permissionPolicy, SecurityLimits securityLimits) {
		
		
		app.registerEvent("app.loadMenu", eventLoadMenu);
		
		osgiCore.registerPlugin(LoadPlugin.class, (item, plugin) ->  {
			Plugin pluginDTO = (Plugin) plugin;
			if(!PluginState.STARTED.name().equals(pluginDTO.getState())) {
				app.fireEvent("ConfiguracaoController.notificacao", pluginDTO.getPluginId());
			}
		});
		
		osgiCore.registerPlugin(OsgiPlugin.class, (extensionPoint, plugin) -> { 
			if(extensionPoint!= null) {
				((OsgiPlugin)extensionPoint).load(new CoreResourses(SESSION, osgiCore, (Plugin)plugin, settingsService,
						osgiCore, hostEnvironment, pluginWorkspaceService, null, null, null,
						pluginManagementService, pluginTestService, secretStore, auditService,
						permissionPolicy, securityLimits));
			}
		});
		
		osgiCore.registerPlugin(SettingsContributor.class, (extensionPoint, plugin) -> {
			if(extensionPoint != null && settingsService != null) {
				settingsService.register((SettingsContributor) extensionPoint);
			}
		});
		
		osgiCore.registerPlugin(ThemeContributor.class, (extensionPoint, plugin) -> {
			if(extensionPoint != null && themeRegistry != null) {
				themeRegistry.register((ThemeContributor) extensionPoint);
			}
		});
		
		osgiCore.registerPlugin(ItemMenu.class, (extensionPoint, plugin) -> {
			if(extensionPoint!= null) {
				PluginContext.set((Plugin) plugin);
				try {
					((ItemMenu)extensionPoint).addItemMenu(app, (Plugin) plugin);
				} finally {
					PluginContext.clear();
				}
			}
		});
		
		osgiCore.registerPlugin(ControllerPlugin.class, (controllerPlugin, plugin) -> {
			if(controllerPlugin!= null) {
				Plugin pluginDTO = (Plugin) plugin;
				Controller newController = ((ControllerPlugin)controllerPlugin).newController(app, pluginDTO);
				app.addController(newController, pluginDTO.getPluginId());
			}
		});
		
	}
}
