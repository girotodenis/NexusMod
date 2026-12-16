package com.dsg.nexusmod.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.PluginLoader;
import com.dsg.nexusmod.updates.PluginOperationLock;
import com.dsg.ui.AppController;

/**
 * Fabrica o monitor da pasta de plugins integrado à UI do host.
 */
public final class PluginLoaderFactory {

	private static final Logger log = LoggerFactory.getLogger(PluginLoaderFactory.class);

	private PluginLoaderFactory() {
	}

	public static PluginLoader create(com.dsg.nexusmod.osgi.OSGiFramework osgiCore, AppController app,
			PluginOperationLock operationLock) {
		return new PluginLoader(osgiCore, new PluginLoader.Listener() {
			@Override
			public void onPluginInstalled(String pluginId) {
				log.trace("plugin instalado: {}", pluginId);
				if (app != null && app.getPanel() != null) {
					app.getPanel().loadMenu();
				}
			}

			@Override
			public void onPluginRemoved(String pluginId) {
				log.trace("plugin removido: {}", pluginId);
				if (app != null) {
					app.removeMenuByPlugin(pluginId);
					if (app.getPanel() != null) {
						app.getPanel().loadMenu();
					}
				}
			}
		}, operationLock);
	}
}
