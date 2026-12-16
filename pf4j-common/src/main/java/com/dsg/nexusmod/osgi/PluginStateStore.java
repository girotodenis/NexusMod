package com.dsg.nexusmod.osgi;

/**
 * Persistência do estado habilitado/desabilitado dos plugins.
 */
public interface PluginStateStore {

	/**
	 * Desativa um plugin: para sua execução e persiste o estado desativado para
	 * que ele não seja iniciado novamente.
	 *
	 * @param pluginId ID do plugin a ser desativado.
	 */
	void disablePlugin(String pluginId);

	/**
	 * Reativa um plugin previamente desativado.
	 *
	 * @param pluginId ID do plugin a ser ativado.
	 */
	void enablePlugin(String pluginId);

	/**
	 * Indica se o plugin está marcado como desativado.
	 *
	 * @param pluginId ID do plugin.
	 */
	boolean isPluginDisabled(String pluginId);
}
