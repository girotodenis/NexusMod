package com.dsg.nexusmod.osgi;

/**
 * Persistência do estado habilitado/desabilitado dos plugins.
 *
 * <p>Permite que a UI de gerenciamento desative/reative plugins e que o
 * carregador consulte se um plugin deve ser iniciado automaticamente. O estado
 * desabilitado é persistido e sobrevive a reinícios da aplicação.</p>
 *
 * @see PluginInstallService
 * @see PluginLifecycle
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
	 * @return {@code true} se o plugin estiver marcado como desativado
	 */
	boolean isPluginDisabled(String pluginId);
}
