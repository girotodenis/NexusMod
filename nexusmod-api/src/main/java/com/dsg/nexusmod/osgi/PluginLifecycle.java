package com.dsg.nexusmod.osgi;

/**
 * Operações de ciclo de vida do framework de plugins.
 */
public interface PluginLifecycle {

	/**
	 * Inicializa e inicia o framework OSGi.
	 */
	void start();

	/**
	 * Para o framework OSGi.
	 */
	void stop();

	/**
	 * Para um bundle específico.
	 *
	 * @param bundleId ID do bundle a ser parado.
	 */
	void stopBundle(String bundleId);

	/**
	 * Reinicia um bundle específico.
	 *
	 * @param bundleId ID do bundle a ser reiniciado.
	 */
	void restartBundle(String bundleId);

	/**
	 * Carrega todos os bundles disponíveis.
	 */
	void loadPlugins();
}
