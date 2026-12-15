package com.dsg.nexusmod;

import java.io.File;

import javax.swing.UIManager;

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
import com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter;
import com.dsg.nexusmod.settings.SqliteSettingsService;
import com.dsg.nexusmod.updates.PluginOperationLock;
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
		OsgiCore osgiCore = new OsgiCore(new Pf4jOSGiAdapter(settingsService, hostEnvironment));

		app = AppUtilities.builder()
				//.lookAndFeel(FlatDarculaLaf.class)
				.size(1124, 768).title("NexusMod").build()
				.getMain();

		app.setAppServices(osgiCore, settingsService, themeRegistry);
		registerPluginOrder(osgiCore, app, hostEnvironment);
		
		app.getPanel().addMenuItem("Sair", UIManager.getIcon("FileView.directoryIcon"), (item) -> {
			try {
				if (pluginLoader != null) {
					pluginLoader.stop();
				}
				osgiCore.stop();
			} catch (Exception e) {
				log.error("Erro ao parar o OSGi", e);
			}finally {
				System.exit(0);
			}
		});
		
		loadPlugin(osgiCore, app, pluginDir);
		
		// Aplica o tema salvo somente após os plugins carregarem, para que
		// temas contribuídos por plugins também possam ser reaplicados.
		app.applySavedTheme();
		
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

	private static void loadPlugin(OsgiCore osgiCore, AppController app, File pluginDir) {
		try {
    		if(!pluginDir.exists()) {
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
			}, PLUGIN_OPERATION_LOCK);
    		pluginLoader.startMonitoring(pluginDir.getCanonicalPath());
    		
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

	private static void registerPluginOrder(OsgiCore osgiCore, AppController app, HostEnvironment hostEnvironment) {
		
		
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
						osgiCore, hostEnvironment));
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
