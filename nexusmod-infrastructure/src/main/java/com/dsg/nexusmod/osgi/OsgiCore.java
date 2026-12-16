package com.dsg.nexusmod.osgi;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Fachada de composição que expõe uma implementação de {@link PluginRuntime}
 * simultaneamente como {@link PluginRuntime} e {@link PluginInstallService}.
 * <p>
 * O wrapper delega todas as operações de ciclo de vida, repositório, estado e
 * registro de extensões à implementação subjacente (normalmente
 * {@link com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter}). Para as operações de
 * instalação, verifica em tempo de execução se o runtime também implementa
 * {@link PluginInstallService}; caso contrário, lança
 * {@link UnsupportedOperationException}.
 * <p>
 * Não mantém estado próprio nem faz sincronização; a thread-safety depende do
 * runtime delegado. A referência ao runtime é definida apenas no construtor e
 * não é alterada após a criação.
 *
 * @see PluginRuntime
 * @see PluginInstallService
 */
public class OsgiCore implements PluginRuntime, PluginInstallService {
	
	/** Runtime de plugins delegado, possivelmente também um instalador. */
	private PluginRuntime osgi;
	
	/**
	 * Cria a fachada em torno do runtime informado.
	 *
	 * @param osgi runtime de plugins que receberá as chamadas; recomenda-se
	 *             não nulo
	 */
	public OsgiCore(PluginRuntime osgi) {
		this.osgi = osgi;
	}

	/**
	 * Inicia o framework de plugins delegado.
	 *
	 * @see PluginLifecycle#start()
	 */
	@Override
	public void start() {
		this.osgi.start();
	}

	/**
	 * Para o framework de plugins delegado.
	 *
	 * @see PluginLifecycle#stop()
	 */
	@Override
	public void stop() {
		this.osgi.stop();
	}

	/**
	 * Instala um bundle a partir de um diretório e, opcionalmente, o inicia.
	 *
	 * @param directoryPath caminho do diretório do bundle
	 * @param started       se {@code true}, inicia o bundle após a instalação
	 * @return identificador do plugin instalado
	 * @see PluginRepository#installBundle(String, boolean)
	 */
	@Override
	public String installBundle(String directoryPath, boolean started) {
		return this.osgi.installBundle(directoryPath, started);
	}	

	/**
	 * Para a execução de um bundle específico.
	 *
	 * @param bundleId identificador do bundle
	 * @see PluginLifecycle#stopBundle(String)
	 */
	@Override
	public void stopBundle(String bundleId) {
		this.osgi.stopBundle(bundleId);
	}

	/**
	 * Reinicia a execução de um bundle específico.
	 *
	 * @param bundleId identificador do bundle
	 * @see PluginLifecycle#restartBundle(String)
	 */
	@Override
	public void restartBundle(String bundleId) {
		this.osgi.restartBundle(bundleId);
	}

	/**
	 * Desinstala um bundle específico.
	 *
	 * @param bundleId identificador do bundle
	 * @see PluginRepository#uninstallBundle(String)
	 */
	@Override
	public void uninstallBundle(String bundleId) {
		this.osgi.uninstallBundle(bundleId);
	}

	/**
	 * Desativa um plugin, parando sua execução e persistindo o estado
	 * desativado.
	 *
	 * @param pluginId identificador do plugin
	 * @see PluginStateStore#disablePlugin(String)
	 */
	@Override
	public void disablePlugin(String pluginId) {
		this.osgi.disablePlugin(pluginId);
	}

	/**
	 * Reativa um plugin previamente desativado.
	 *
	 * @param pluginId identificador do plugin
	 * @see PluginStateStore#enablePlugin(String)
	 */
	@Override
	public void enablePlugin(String pluginId) {
		this.osgi.enablePlugin(pluginId);
	}

	/**
	 * Consulta se um plugin está marcado como desativado.
	 *
	 * @param pluginId identificador do plugin
	 * @return {@code true} se o plugin estiver desativado
	 * @see PluginStateStore#isPluginDisabled(String)
	 */
	@Override
	public boolean isPluginDisabled(String pluginId) {
		return this.osgi.isPluginDisabled(pluginId);
	}

	/**
	 * Registra um handler para o ponto de extensão informado.
	 *
	 * @param <T>     tipo do ponto de extensão
	 * @param type    classe do ponto de extensão
	 * @param handler handler chamado quando uma extensão é contribuída ou removida
	 * @see PluginExtensionRegistry#registerPlugin(Class, BiConsumer)
	 */
	@Override
	public <T> void registerPlugin(Class<T> type, BiConsumer<T, Plugin> handler) {
		this.osgi.registerPlugin(type, handler);
	}

	/**
	 * Lista os bundles atualmente carregados no gerenciador.
	 *
	 * @return lista de plugins carregados
	 * @see PluginRepository#bundles()
	 */
	@Override
	public List<Plugin> bundles() {
		return this.osgi.bundles();
	}

	/**
	 * Lista os plugins disponíveis na pasta de plugins, incluindo os
	 * desativados ou ainda não carregados.
	 *
	 * @return lista de plugins disponíveis
	 * @see PluginRepository#availablePlugins()
	 */
	@Override
	public List<Plugin> availablePlugins() {
		return this.osgi.availablePlugins();
	}

	/**
	 * Carrega todos os bundles disponíveis no runtime delegado.
	 *
	 * @see PluginLifecycle#loadPlugins()
	 */
	@Override
	public void loadPlugins() {
		this.osgi.loadPlugins();
	}

	/**
	 * Remove um bundle da pasta de plugins.
	 *
	 * @param pluginId identificador do plugin
	 * @see PluginRepository#deleteBundle(String)
	 */
	@Override
	public void deleteBundle(String pluginId) {
		this.osgi.deleteBundle(pluginId);
	}

	/**
	 * Copia um JAR de plugin para a pasta de plugins do host.
	 *
	 * @param canonicalPath caminho canônico do arquivo
	 * @see PluginRepository#copyInstallBundle(String)
	 */
	@Override
	public void copyInstallBundle(String canonicalPath) {
		this.osgi.copyInstallBundle(canonicalPath);
	}

	/**
	 * Inspeciona um JAR de plugin delegando ao runtime, desde que ele implemente
	 * {@link PluginInstallService}.
	 *
	 * @param jarPath caminho do JAR a inspecionar
	 * @return a inspeção produzida pelo runtime
	 * @throws UnsupportedOperationException se o runtime delegado não suportar
	 *                                       {@link PluginInstallService}
	 */
	@Override
	public PluginInspection inspect(Path jarPath) {
		return installer().inspect(jarPath);
	}

	/**
	 * Instala um plugin delegando ao runtime, desde que ele implemente
	 * {@link PluginInstallService}.
	 *
	 * @param jarPath caminho do JAR a instalar
	 * @param options opções de instalação
	 * @return o resultado da instalação produzido pelo runtime
	 * @throws UnsupportedOperationException se o runtime delegado não suportar
	 *                                       {@link PluginInstallService}
	 */
	@Override
	public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
		return installer().install(jarPath, options);
	}

	/**
	 * Desinstala um plugin delegando ao runtime, desde que ele implemente
	 * {@link PluginInstallService}.
	 *
	 * @param pluginId identificador do plugin
	 * @return o resultado da desinstalação produzido pelo runtime
	 * @throws UnsupportedOperationException se o runtime delegado não suportar
	 *                                       {@link PluginInstallService}
	 */
	@Override
	public PluginUninstallResult uninstall(String pluginId) {
		return installer().uninstall(pluginId);
	}

	/**
	 * Obtém o runtime delegado como {@link PluginInstallService}, validando o
	 * suporte às operações de instalação.
	 *
	 * @return o próprio runtime, convertido para {@link PluginInstallService}
	 * @throws UnsupportedOperationException se o runtime não implementar
	 *                                       {@link PluginInstallService}
	 */
	private PluginInstallService installer() {
		if (osgi instanceof PluginInstallService service) {
			return service;
		}
		throw new UnsupportedOperationException(
				"Implementação do framework não oferece suporte a PluginInstallService: " + osgi.getClass().getName());
	}

//	@Override
//	public void loadBundles(String directoryPath) {
//		 this.osgi.loadBundles(directoryPath);
//	}

}
