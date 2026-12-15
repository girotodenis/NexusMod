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
import com.dsg.nexusmod.osgi.LoadPlugin;
import com.dsg.nexusmod.osgi.OsgiCore;
import com.dsg.nexusmod.osgi.OsgiPlugin;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginLoader;
import com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter;
import com.dsg.nexusmod.ui.ControllerPlugin;
import com.dsg.nexusmod.ui.ItemMenu;
import com.dsg.ui.AppController;
import com.dsg.ui.AppUtilities;

public class Main {
	
	private static final Logger log = LoggerFactory.getLogger(Main.class);
	
	private static DatabaseSession SESSION;
	private static File APP_HOME = resolveAppHome();
	private static PluginLoader pluginLoader;
	
	static AppController app;
	
	static AbstractEventListener<Object> eventLoadMenu = (valor)->{
		app.getPanel().loadMenu();
	};
	
	public static void main(String[] args) {
		OsgiCore osgiCore = new OsgiCore(new Pf4jOSGiAdapter());

		APP_HOME = resolveAppHome();
		File pluginDir = new File(APP_HOME, "plugins");
		File dbDir = new File(APP_HOME, "db");
		
		creatSessionDB(dbDir);
		
		app = AppUtilities.builder()
				//.lookAndFeel(FlatDarculaLaf.class)
				.size(1124, 768).title("Teste OSGi").build()
				.getMain();

		registerPluginOrder(osgiCore, app);
		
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
		
	}

	private static void creatSessionDB(File dbDir) {
		try {
			if(!dbDir.exists()) {
				dbDir.mkdirs();
			}
			String dbURL = String.format("jdbc:sqlite:%s/%s", dbDir.getCanonicalPath(), "app.db");
			DatabaseManager.initialize(dbURL);
			SESSION = new DatabaseSession();
		} catch (Exception e) {
			log.error("Erro ao inicializar o banco de dados", e);
		}
	}

	private static void loadPlugin(OsgiCore osgiCore, AppController app, File pluginDir) {
		try {
    		if(!pluginDir.exists()) {
    			pluginDir.mkdirs();
    		}
    		pluginLoader = new PluginLoader(osgiCore);
    		pluginLoader.startMonitoring(pluginDir.getCanonicalPath(), (pathJar, started)->{
    			log.trace("loadMenu started: {}", started);
				app.getPanel().loadMenu();
    		});
    		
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

	private static void registerPluginOrder(OsgiCore osgiCore, AppController app) {
		
		
		app.registerEvent("app.loadMenu", eventLoadMenu);
		
		osgiCore.registerPlugin(LoadPlugin.class, (item, plugin) ->  {
			Plugin pluginDTO = (Plugin) plugin;
			if(!PluginState.STARTED.name().equals(pluginDTO.getState())) {
				app.fireEvent("ConfiguracaoController.notificacao", pluginDTO.getPluginId());
			}
		});
		
		osgiCore.registerPlugin(OsgiPlugin.class, (extensionPoint, plugin) -> { 
			if(extensionPoint!= null) {
				((OsgiPlugin)extensionPoint).load(new CoreResourses(SESSION, osgiCore, (Plugin)plugin) );
			}
		});
		
		osgiCore.registerPlugin(ItemMenu.class, (extensionPoint, plugin) -> {
			if(extensionPoint!= null) {
				((ItemMenu)extensionPoint).addItemMenu(app);
			}
		});
		
		osgiCore.registerPlugin(ControllerPlugin.class, (controllerPlugin, plugin) -> {
			if(controllerPlugin!= null) {
				Plugin pluginDTO = (Plugin) plugin;
				Controller newController = ((ControllerPlugin)controllerPlugin).newController(app, pluginDTO);
				app.addController(newController);
			}
		});
		
	}
}
