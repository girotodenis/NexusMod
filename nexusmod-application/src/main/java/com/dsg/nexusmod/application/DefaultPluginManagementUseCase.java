package com.dsg.nexusmod.application;

import java.util.List;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.di.Service;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginRepository;
import com.dsg.nexusmod.osgi.PluginStateStore;

/**
 * Implementação padrão de {@link PluginManagementUseCase}, apoiada apenas nos
 * ports de repositório/estado e no serviço de instalação.
 *
 * <p>Esta classe é marcada com {@link Service} e instanciada pelo
 * {@link com.dsg.nexusmod.di.ApplicationComposer} quando a UI solicita
 * {@link PluginManagementUseCase}. Ela não mantém estado próprio além das
 * dependências injetadas e delega cada operação diretamente ao port
 * correspondente: operações de listagem e remoção vão para
 * {@link PluginRepository}, ativação/desativação vão para
 * {@link PluginStateStore}, e {@link #installService()} devolve o serviço de
 * instalação decorado fornecido pelo bootstrap.</p>
 *
 * <p>Não lança exceções específicas: eventuais erros dos ports (E/S, runtime
 * PF4J) propagam-se sem tradução. A threadabilidade depende dos ports
 * subjacentes; a classe em si não guarda estado mutável.</p>
 */
@Service
public class DefaultPluginManagementUseCase implements PluginManagementUseCase {

	private final PluginRepository repository;
	private final PluginStateStore stateStore;
	private final PluginInstallService installService;

	/**
	 * Cria o use-case com os ports necessários.
	 *
	 * @param repository    repositório de plugins do host, responsável por
	 *                      listagens, cópia e remoção de bundles.
	 * @param stateStore    armazenamento do estado habilitado/desabilitado dos
	 *                      plugins.
	 * @param installService serviço de instalação (normalmente decorado) usado
	 *                      pelo host e exposto à UI.
	 */
	@Inject
	public DefaultPluginManagementUseCase(PluginRepository repository, PluginStateStore stateStore,
			PluginInstallService installService) {
		this.repository = repository;
		this.stateStore = stateStore;
		this.installService = installService;
	}

	/**
	 * Delega a listagem dos bundles carregados ao repositório.
	 *
	 * @return lista de plugins carregados no runtime.
	 * @see PluginRepository#bundles()
	 */
	@Override
	public List<Plugin> bundles() {
		return repository.bundles();
	}

	/**
	 * Delega a listagem dos plugins disponíveis (incluindo desativados e não
	 * carregados) ao repositório.
	 *
	 * @return lista de plugins disponíveis na pasta de plugins.
	 * @see PluginRepository#availablePlugins()
	 */
	@Override
	public List<Plugin> availablePlugins() {
		return repository.availablePlugins();
	}

	/**
	 * Solicita ao repositório a cópia do JAR indicado para a pasta de plugins
	 * monitorada.
	 *
	 * @param canonicalPath caminho canônico do arquivo JAR de origem.
	 * @see PluginRepository#copyInstallBundle(String)
	 */
	@Override
	public void copyInstallBundle(String canonicalPath) {
		repository.copyInstallBundle(canonicalPath);
	}

	/**
	 * Persiste e aplica a desativação do plugin no armazenamento de estado.
	 *
	 * @param pluginId identificador do plugin a desativar.
	 * @see PluginStateStore#disablePlugin(String)
	 */
	@Override
	public void disablePlugin(String pluginId) {
		stateStore.disablePlugin(pluginId);
	}

	/**
	 * Remove a marcação de desativado do plugin e o habilita novamente.
	 *
	 * @param pluginId identificador do plugin a reativar.
	 * @see PluginStateStore#enablePlugin(String)
	 */
	@Override
	public void enablePlugin(String pluginId) {
		stateStore.enablePlugin(pluginId);
	}

	/**
	 * Consulta no armazenamento de estado se o plugin está desativado.
	 *
	 * @param pluginId identificador do plugin.
	 * @return {@code true} se o plugin estiver marcado como desativado.
	 * @see PluginStateStore#isPluginDisabled(String)
	 */
	@Override
	public boolean isPluginDisabled(String pluginId) {
		return stateStore.isPluginDisabled(pluginId);
	}

	/**
	 * Solicita ao repositório a remoção/desinstalação do bundle do plugin.
	 *
	 * @param pluginId identificador do plugin a remover.
	 * @see PluginRepository#deleteBundle(String)
	 */
	@Override
	public void deleteBundle(String pluginId) {
		repository.deleteBundle(pluginId);
	}

	/**
	 * Retorna o serviço de instalação injetado.
	 *
	 * @return serviço de instalação de plugins do host.
	 */
	@Override
	public PluginInstallService installService() {
		return installService;
	}
}
