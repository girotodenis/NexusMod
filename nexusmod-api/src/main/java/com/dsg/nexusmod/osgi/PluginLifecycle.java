package com.dsg.nexusmod.osgi;

/**
 * Operações de ciclo de vida do framework de plugins.
 *
 * <p>Abstrai o gerenciador de plugins (PF4J/OSGi adaptado) para que o
 * bootstrap e os serviços do host possam iniciar, parar, reiniciar e
 * recarregar o framework e plugins individuais sem depender diretamente da
 * biblioteca PF4J. A nomenclatura de "bundle" remete ao modelo OSGi
 * originalmente usado.</p>
 *
 * <p>As transições de estado do PF4J são efetivamente executadas pela
 * implementação de infraestrutura ({@code Pf4jLifecycleAdapter} /
 * {@code OsgiCore}). Erros de inicialização ou parada são normalmente
 * propagados como exceções de runtime ou expostos nos resultados dos serviços
 * de instalação.</p>
 *
 * @see PluginRepository
 * @see PluginInstallService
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
