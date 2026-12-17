package com.dsg.nexusmod.osgi.pf4j;

import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.function.BiConsumer;

import org.pf4j.DefaultPluginManager;
import org.pf4j.PluginManager;
import org.pf4j.PluginState;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.osgi.ExtensionPointRegistry;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.PluginRuntime;
import com.dsg.nexusmod.osgi.ObserverRegistrar;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInspection;
import com.dsg.nexusmod.osgi.PluginInstallOptions;
import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginServicesProvider;
import com.dsg.nexusmod.osgi.PluginUninstallResult;
import com.dsg.nexusmod.telemetry.TelemetryPort;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.ui.HostEventBus;

/**
 * Fachada compatível sobre o adaptador PF4J, mantida durante a transição para as classes
 * especializadas.
 *
 * <p>Esta classe implementa os ports compostos {@link PluginRuntime} (ciclo de vida,
 * repositório de plugins, estado e registro de extensões) e {@link PluginInstallService}
 * (inspeção, instalação e desinstalação), delegando todas as operações concretas aos
 * componentes:</p>
 * <ul>
 *   <li>{@link Pf4jLifecycleAdapter} — start/stop, carregamento de extensões, observers,
 *       controle de plugins desativados e publicação de {@code PluginUnloaded};</li>
 *   <li>{@link PluginInstallCoordinator} — inspeção, instalação transacional com backup e
 *       rollback, e desinstalação;</li>
 *   <li>{@link PluginDescriptorReader} — leitura e validação de {@code plugin.properties};</li>
 *   <li>{@link PluginDependencyResolver} — validação de dependências;</li>
 *   <li>{@link Pf4jPluginStateStore} — persistência do estado desativado.</li>
 * </ul>
 *
 * <p>No construtor principal é criado um {@link DefaultPluginManager} do PF4J compartilhado
 * por todos os componentes, garantindo uma única instância do gerenciador; um
 * {@link ObserverRegistrar} é construído com o {@link EventBus} informado (ou com um
 * {@link HostEventBus} padrão quando nenhum é fornecido). Os construtores secundários
 * existem para facilitar o uso em testes e na composição da aplicação, preenchendo os
 * argumentos restantes com valores padrão.</p>
 *
 * <p>As referências internas são {@code final} e imutáveis após a construção; as garantias de
 * sincronização das operações de instalação/desinstalação são fornecidas internamente pelo
 * {@link PluginInstallCoordinator}. Comportamentos específicos:</p>
 * <ul>
 *   <li>{@link #uninstallBundle(String)} registra um aviso quando a desinstalação falha,
 *       pois o contrato antigo não retorna resultado;</li>
 *   <li>{@link #enablePlugin(String)} combina a reativação persistida com a tentativa de
 *       instalar a partir do JAR ou reiniciar o plugin já carregado.</li>
 * </ul>
 *
 * @deprecated use {@link Pf4jLifecycleAdapter}, {@link PluginInstallCoordinator},
 *             {@link PluginDependencyResolver}, {@link PluginDescriptorReader} e
 *             {@link Pf4jPluginStateStore} diretamente.
 */
@Deprecated
public class Pf4jOSGiAdapter implements PluginRuntime, PluginInstallService {

	/** Gerenciador PF4J compartilhado pelos componentes delegados. */
	private final PluginManager pluginManager;

	/** Armazenador do estado desativado; também usado na reativação de plugins. */
	private final Pf4jPluginStateStore stateStore;

	/** Leitor de descritores usado indiretamente pelo coordenador de instalação. */
	private final PluginDescriptorReader descriptorReader;

	/** Executor das operações de ciclo de vida e repositório. */
	private final Pf4jLifecycleAdapter lifecycle;

	/** Executor das operações de inspeção, instalação e desinstalação. */
	private final PluginInstallCoordinator coordinator;

	/**
	 * Cria a fachada com valores padrão: sem configurações, ambiente resolvido pelo host, sem
	 * barramento de eventos explícito, registro de extensões vazio e sem provedor de serviços.
	 */
	public Pf4jOSGiAdapter() {
		this(null, HostEnvironment.resolve(), null, new ExtensionPointRegistry(), null);
	}

	/**
	 * Cria a fachada com o serviço de configurações informado e demais valores padrão.
	 *
	 * @param settingsService serviço usado para persistir plugins desativados; pode ser
	 *                        {@code null}
	 */
	public Pf4jOSGiAdapter(SettingsService settingsService) {
		this(settingsService, HostEnvironment.resolve(), null, new ExtensionPointRegistry(), null);
	}

	/**
	 * Cria a fachada com configurações e ambiente do host explícitos.
	 *
	 * @param settingsService serviço de configurações; pode ser {@code null}
	 * @param hostEnvironment ambiente do host, com a pasta de plugins; quando {@code null},
	 *                        é resolvido via {@link HostEnvironment#resolve()}
	 */
	public Pf4jOSGiAdapter(SettingsService settingsService, HostEnvironment hostEnvironment) {
		this(settingsService, hostEnvironment, null, new ExtensionPointRegistry(), null);
	}

	/**
	 * Cria a fachada com configurações, ambiente e barramento de eventos explícitos.
	 *
	 * @param settingsService serviço de configurações; pode ser {@code null}
	 * @param hostEnvironment ambiente do host; quando {@code null}, usa o valor resolvido
	 * @param eventBus        barramento para publicação de eventos como {@code PluginUnloaded};
	 *                        quando {@code null}, usa um {@link HostEventBus}
	 */
	public Pf4jOSGiAdapter(SettingsService settingsService, HostEnvironment hostEnvironment, EventBus eventBus) {
		this(settingsService, hostEnvironment, eventBus, new ExtensionPointRegistry(), null);
	}

	/**
	 * Construtor principal que compõe todos os delegados com um único {@link PluginManager}.
	 *
	 * <p>Cria o {@link DefaultPluginManager}, o {@link Pf4jPluginStateStore}, o
	 * {@link PluginDependencyResolver}, o {@link PluginDescriptorReader}, o
	 * {@link ObserverRegistrar}, o {@link Pf4jLifecycleAdapter} e o
	 * {@link PluginInstallCoordinator}, encadeando-os conforme descrito na documentação da
	 * classe. Nenhuma operação de I/O ou carregamento de plugin é realizada aqui.</p>
	 *
	 * @param settingsService   serviço de configurações para o estado desativado; pode ser
	 *                          {@code null}
	 * @param hostEnvironment   ambiente do host; quando {@code null}, é resolvido via
	 *                          {@link HostEnvironment#resolve()}
	 * @param eventBus          barramento de eventos; quando {@code null}, o
	 *                          {@link ObserverRegistrar} usa um {@link HostEventBus}
	 * @param registry          registro de pontos de extensão; quando {@code null}, o
	 *                          ciclo de vida cria um {@link ExtensionPointRegistry} vazio
	 * @param servicesProvider  provedor de serviços/observers entregues às extensões; pode
	 *                          ser {@code null}
	 */
	public Pf4jOSGiAdapter(SettingsService settingsService, HostEnvironment hostEnvironment, EventBus eventBus,
			ExtensionPointRegistry registry, PluginServicesProvider servicesProvider) {
		HostEnvironment env = hostEnvironment != null ? hostEnvironment : HostEnvironment.resolve();
		this.pluginManager = new DefaultPluginManager();
		this.stateStore = new Pf4jPluginStateStore(settingsService);
		PluginDependencyResolver dependencyResolver = new PluginDependencyResolver(pluginManager, env);
		this.descriptorReader = new PluginDescriptorReader(pluginManager, dependencyResolver);
		ObserverRegistrar observerRegistrar = new ObserverRegistrar(eventBus != null ? eventBus : new HostEventBus());
		this.lifecycle = new Pf4jLifecycleAdapter(pluginManager, env, eventBus,
				registry, stateStore, servicesProvider, observerRegistrar, descriptorReader);
		this.coordinator = new PluginInstallCoordinator(pluginManager, env, descriptorReader, lifecycle);
	}

	/**
	 * Inicia o runtime delegando ao {@link Pf4jLifecycleAdapter}, que carrega e inicia os
	 * plugins e impede o início dos marcados como desativados.
	 */
	/**
	 * Define a porta de telemetria usada para auditar o ciclo de vida dos plugins.
	 *
	 * @param telemetry porta do host; {@code null} usa porta no-op
	 */
	public void setTelemetryPort(TelemetryPort telemetry) {
		lifecycle.setTelemetryPort(telemetry);
	}

	@Override
	public void start() {
		lifecycle.start();
	}

	/**
	 * Encerra o runtime delegando ao {@link Pf4jLifecycleAdapter}: para todos os plugins,
	 * dispara stop/dispose, descarrega extensões, remove observers e publica os eventos
	 * correspondentes.
	 */
	@Override
	public void stop() {
		lifecycle.stop();
	}

	/**
	 * Instala um plugin a partir de um caminho de arquivo via
	 * {@link PluginInstallCoordinator#installBundle(String, boolean)}.
	 *
	 * @param directoryPath caminho do JAR do plugin
	 * @param started       indica se o plugin deve ser iniciado após a instalação
	 * @return o identificador do plugin instalado
	 * @throws IllegalArgumentException se o caminho estiver ausente ou em branco
	 * @throws IllegalStateException    se a instalação falhar, com o código de erro e a
	 *                                  mensagem do resultado
	 */
	@Override
	public String installBundle(String directoryPath, boolean started) {
		return coordinator.installBundle(directoryPath, started);
	}

	/**
	 * Para um plugin em execução e libera suas extensões, responsabilidades de observer e
	 * serviços, delegando ao {@link Pf4jLifecycleAdapter}.
	 *
	 * @param bundleId identificador do plugin
	 */
	@Override
	public void stopBundle(String bundleId) {
		lifecycle.stopBundle(bundleId);
	}

	/**
	 * Para e inicia novamente o plugin, recarregando suas extensões, quando ele está em
	 * estado compatível e não está desativado, delegando ao {@link Pf4jLifecycleAdapter}.
	 *
	 * @param bundleId identificador do plugin
	 */
	@Override
	public void restartBundle(String bundleId) {
		lifecycle.restartBundle(bundleId);
	}

	/**
	 * Desinstala o plugin via {@link PluginInstallCoordinator#uninstall(String)}; como o
	 * contrato não retorna resultado, apenas registra um aviso em caso de falha.
	 *
	 * @param bundleId identificador do plugin a desinstalar
	 */
	@Override
	public void uninstallBundle(String bundleId) {
		PluginUninstallResult result = coordinator.uninstall(bundleId);
		if (!result.success()) {
			org.slf4j.LoggerFactory.getLogger(Pf4jOSGiAdapter.class)
					.warn("Falha ao desinstalar o plugin {} [{}]: {}", bundleId, result.errorCode(), result.message());
		}
	}

	/**
	 * Desativa o plugin: se estiver iniciado, para-o e, em seguida, persiste a marcação de
	 * desativado, delegando ao {@link Pf4jLifecycleAdapter}.
	 *
	 * @param pluginId identificador do plugin
	 */
	@Override
	public void disablePlugin(String pluginId) {
		lifecycle.disablePlugin(pluginId);
	}

	/**
	 * Reativa o plugin removendo a marcação de desativado e garantindo que ele esteja em
	 * execução.
	 *
	 * <p>Além de delegar ao state store, tenta reativar o plugin no runtime:</p>
	 * <ul>
	 *   <li>se o plugin não está carregado no {@link PluginManager}, procura seu JAR em disco
	 *       e dispara uma instalação com opções padrão;</li>
	 *   <li>se está carregado mas não {@code STARTED}, reinicia o bundle.</li>
	 * </ul>
	 * <p>Falhas nessa ativação são registradas como aviso, mantendo a semântica original de
	 * método sem retorno. Entradas nulas ou em branco são ignoradas.</p>
	 *
	 * @param pluginId identificador do plugin a reativar
	 */
	@Override
	public void enablePlugin(String pluginId) {
		if (pluginId == null || pluginId.isBlank()) {
			return;
		}
		stateStore.enablePlugin(pluginId);
		org.pf4j.PluginWrapper plugin = pluginManager.getPlugin(pluginId);
		if (plugin == null) {
			String jar = lifecycle.findJarByPluginId(pluginId);
			if (jar != null) {
				PluginInstallResult installResult = coordinator.install(Path.of(jar), PluginInstallOptions.defaults());
				if (!installResult.success()) {
					org.slf4j.LoggerFactory.getLogger(Pf4jOSGiAdapter.class)
							.warn("Falha ao ativar o plugin {} [{}]: {}", pluginId,
									installResult.errorCode(), installResult.message());
				}
			} else {
				org.slf4j.LoggerFactory.getLogger(Pf4jOSGiAdapter.class)
						.warn("Jar do plugin {} não encontrado para ativação", pluginId);
			}
		} else if (plugin.getPluginState() != PluginState.STARTED) {
			lifecycle.restartBundle(pluginId);
		}
		lifecycle.auditLifecycleEvent("ENABLE", pluginId, "Plugin reativado");
	}

	/**
	 * Consulta se o plugin está marcado como desativado, delegando ao estado persistido via
	 * {@link Pf4jLifecycleAdapter#isPluginDisabled(String)}.
	 *
	 * @param pluginId identificador do plugin
	 * @return {@code true} se desativado, {@code false} caso contrário
	 */
	@Override
	public boolean isPluginDisabled(String pluginId) {
		return lifecycle.isPluginDisabled(pluginId);
	}

	/**
	 * Registra um handler para um tipo de extensão no {@link ExtensionPointRegistry}, delegando
	 * ao {@link Pf4jLifecycleAdapter}.
	 *
	 * @param type    tipo da extensão (por exemplo, um provedor de tela)
	 * @param handler callback invocado quando uma extensão daquele tipo for carregada
	 * @param <T>     tipo da extensão
	 */
	@Override
	public <T> void registerPlugin(Class<T> type, BiConsumer<T, Plugin> handler) {
		lifecycle.registerPlugin(type, handler);
	}

	/**
	 * Lista os plugins atualmente carregados no {@link PluginManager} como DTOs de domínio,
	 * delegando ao {@link Pf4jLifecycleAdapter}.
	 *
	 * @return lista de plugins carregados com estado, versão e descrição
	 */
	@Override
	public List<Plugin> bundles() {
		return lifecycle.bundles();
	}

	/**
	 * Lista todos os plugins disponíveis: os carregados no {@link PluginManager} mais os JARs
	 * presentes na pasta de plugins ainda não carregados, delegando ao
	 * {@link Pf4jLifecycleAdapter}.
	 *
	 * @return lista de plugins conciliando estado em memória e arquivos em disco
	 */
	@Override
	public List<Plugin> availablePlugins() {
		return lifecycle.availablePlugins();
	}

	/**
	 * Solicita ao {@link PluginManager} o carregamento dos plugins da pasta configurada,
	 * delegando ao {@link Pf4jLifecycleAdapter}.
	 */
	@Override
	public void loadPlugins() {
		lifecycle.loadPlugins();
	}

	/**
	 * Desinstala completamente o plugin (parando-o, liberando extensões/observers/serviços,
	 * removendo-o do {@link PluginManager} e apagando o JAR do disco), delegando ao
	 * {@link PluginInstallCoordinator#uninstall(String)}. Quando a desinstalação falha,
	 * apenas registra um aviso, pois o contrato legado não retorna resultado.
	 *
	 * @param pluginId identificador do plugin
	 */
	@Override
	public void deleteBundle(String pluginId) {
		PluginUninstallResult result = coordinator.uninstall(pluginId);
		if (result.success()) {
			lifecycle.removeDisabled(pluginId);
		} else {
			org.slf4j.LoggerFactory.getLogger(Pf4jOSGiAdapter.class)
					.warn("Falha ao remover o plugin {} [{}]: {}", pluginId, result.errorCode(), result.message());
		}
	}

	/**
	 * Copia um arquivo de plugin para a pasta de plugins do host, delegando ao
	 * {@link Pf4jLifecycleAdapter}.
	 *
	 * @param canonicalPath caminho canônico do arquivo de origem
	 */
	@Override
	public void copyInstallBundle(String canonicalPath) {
		lifecycle.copyInstallBundle(canonicalPath);
	}

	/**
	 * Inspeciona um JAR sem instalá-lo, delegando ao
	 * {@link PluginInstallCoordinator#inspect(Path)}.
	 *
	 * @param jarPath caminho do JAR
	 * @return a inspeção com metadados e eventuais problemas
	 */
	@Override
	public PluginInspection inspect(Path jarPath) {
		return coordinator.inspect(jarPath);
	}

	/**
	 * Instala ou substitui um plugin, delegando ao
	 * {@link PluginInstallCoordinator#install(Path, PluginInstallOptions)}.
	 *
	 * @param jarPath caminho do JAR
	 * @param options opções de instalação; quando {@code null}, são usados os padrões
	 * @return o resultado tipado da instalação, incluindo estado e rollback
	 */
	@Override
	public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
		return coordinator.install(jarPath, options);
	}

	/**
	 * Desinstala um plugin, parando-o, liberando extensões/observers/serviços e removendo-o
	 * do {@link PluginManager}, delegando ao
	 * {@link PluginInstallCoordinator#uninstall(String)}.
	 *
	 * @param pluginId identificador do plugin
	 * @return o resultado tipado da desinstalação
	 */
	@Override
	public PluginUninstallResult uninstall(String pluginId) {
		return coordinator.uninstall(pluginId);
	}

	/**
	 * Lê as propriedades do descritor {@code plugin.properties} de um plugin, delegando ao
	 * {@link PluginDescriptorReader#getPluginProperties(Path)}.
	 *
	 * @param pluginPath caminho do JAR do plugin
	 * @return as propriedades do descriptor
	 * @throws RuntimeException se o arquivo não for um JAR de plugin válido
	 */
	public static Properties getPluginProperties(Path pluginPath) {
		return PluginDescriptorReader.getPluginProperties(pluginPath);
	}
}
