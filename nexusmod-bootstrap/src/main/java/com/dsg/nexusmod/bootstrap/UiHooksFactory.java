package com.dsg.nexusmod.bootstrap;

import javax.swing.SwingUtilities;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.LoadMenuRequested;
import com.dsg.nexusmod.updates.PluginUiHooks;
import com.dsg.ui.AppController;

/**
 * Fabrica os hooks de UI usados pelo fluxo de atualização de plugins.
 */
public final class UiHooksFactory {

	private UiHooksFactory() {
	}

	public static PluginUiHooks create(AppController app, EventBus eventBus) {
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
					if (eventBus != null) {
						eventBus.publish(new LoadMenuRequested());
					}
				});
			}
		};
	}
}
