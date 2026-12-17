package com.dsg.nexusmod.osgi.pf4j;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.BiConsumer;

import org.pf4j.ExtensionPoint;
import org.pf4j.PluginManager;
import org.pf4j.PluginState;
import org.pf4j.PluginWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.PluginUnloaded;
import com.dsg.nexusmod.osgi.ExtensionPointRegistry;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.ObserverRegistrar;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginLifecycle;
import com.dsg.nexusmod.osgi.PluginRepository;
import com.dsg.nexusmod.osgi.PluginServicesProvider;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.osgi.PluginStateStore;
import com.dsg.nexusmod.telemetry.AuditEvents;
import com.dsg.nexusmod.telemetry.Outcome;
import com.dsg.nexusmod.telemetry.Severity;
import com.dsg.nexusmod.telemetry.TelemetryPort;

import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.readPluginProperties;
import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.trimToNull;

/**
 * Adapter de ciclo de vida de plugins baseado no PF4J, implementando os ports
 * {@link PluginLifecycle} e {@link PluginRepository}.
 *
 * <p>Concentra as operações de start/stop/load/unload de plugins, carregamento e descarga
 * de extensões, registro/desassociação de observers e publicação do evento
 * {@link PluginUnloaded}. Colabora com:</p>
 * <ul>
 *   <li>{@link PluginManager} do PF4J — fonte de verdade dos plugins carregados,
 *       estado e extensões;</li>
 *   <li>{@link HostEnvironment} — pasta de plugins usada para listar JARs ainda não
 *       carregados e localizar o arquivo de um plugin pelo ID;</li>
 *   <li>{@link ExtensionPointRegistry} — associação entre tipos de extensão e os
 *       handlers de carregamento/descarga;</li>
 *   <li>{@link ObserverRegistrar} — assinatura e remoção de observers dos plugins;</li>
 *   <li>{@link PluginServicesProvider} — criação de {@code PluginServices}, injeção em
 *       extensões e instâncias do plugin, descarte e liberação de escopo;</li>
 *   <li>{@link PluginStateStore} — estado desativado persistido (impede o início e
 *       detecção de plugins desativados);</li>
 *   <li>{@link PluginDescriptorReader} — leitura de {@code plugin.homepage} ao montar DTOs;</li>
 *   <li>{@link EventBus} — publicação de {@link PluginUnloaded}.</li>
 * </ul>
 *
 * <p><strong>Fluxo de ciclo de vida.</strong> No {@link #start()} o PF4J carrega e inicia
 * todos os plugins e, em seguida, aqueles marcados como desativados são interrompidos. Ao
 * instalar/iniciar um plugin, o {@link PluginInstallCoordinator} chama
 * {@link #loadPluginExtensions(String, PluginWrapper, boolean)}, que limpa flags de
 * idempotência, injeta serviços, carrega extensões por tipo registrado, compõe observers e
 * registra os handlers na UI. Ao parar/desinstalar/substituir, o fluxo é
 * stop do PF4J, {@link #fireStop(String)}, {@link #fireDispose(String)},
 * {@link #unloadExtensions(String, boolean)} e descarga no PF4J.</p>
 *
 * <p><strong>Estado e idempotência.</strong> A classe mantém mapas em memória sem
 * sincronização explícita: {@code extensionsByPlugin} e {@code pluginDtos} (por plugin) e os
 * conjuntos {@code stoppedPlugins}, {@code disposedPlugins} e {@code unloadedPlugins}, que
 * garantem que stop, dispose e unload sejam executados uma única vez por ciclo de carga.
 * Esses conjuntos são limpos no {@code loadPluginExtensions} para permitir recargas. O
 * acesso concorrente deve ser coordenado externamente (por exemplo, pelo lock de operações
 * do host e pelo {@link PluginInstallCoordinator}).</p>
 *
 * <p><strong>Recursos liberados.</strong> No unload são descarregadas as extensões via
 * {@link ExtensionPointRegistry#unload(Class, Object, Plugin)}, removidos os observers do
 * plugin, liberado o escopo de serviços via
 * {@link PluginServicesProvider#release(String)} e, opcionalmente, publicado
 * {@link PluginUnloaded}. No {@link #stop()} todos os observers são removidos com
 * {@link ObserverRegistrar#unregisterAll()}.</p>
 */
public class Pf4jLifecycleAdapter implements PluginLifecycle, PluginRepository {

	/** Logger para diagnósticos de ciclo de vida e falhas toleradas. */
	private static final Logger log = LoggerFactory.getLogger(Pf4jLifecycleAdapter.class);

	/**
	 * Par que associa o tipo de extensão registrado à instância de extensão carregada do
	 * plugin.
	 *
	 * @param type      tipo da extensão registrado no {@link ExtensionPointRegistry}
	 * @param extension instância da extensão obtida do {@link PluginManager}
	 */
	record LoadedExtension(Class<?> type, Object extension) {
	}

	/** Gerenciador PF4J que mantém o estado real dos plugins. */
	private final PluginManager pluginManager;

	/** Ambiente do host com a pasta de plugins. */
	private final HostEnvironment hostEnvironment;

	/** Registrador de observers associados a cada plugin. */
	private final ObserverRegistrar observerRegistrar;

	/** Barramento para publicação de {@link PluginUnloaded}. */
	private final EventBus eventBus;

	/** Registro de tipos de extensão e handlers de carga/descarga. */
	private final ExtensionPointRegistry registry;

	/** Estado desativado persistido; pode ser {@code null}. */
	private final PluginStateStore stateStore;

	/** Provedor de serviços do plugin; pode ser {@code null}. */
	private final PluginServicesProvider servicesProvider;

	/** Leitor de descritores usado para obter {@code plugin.homepage}. */
	private final PluginDescriptorReader descriptorReader;

	/** Extensões carregadas por plugin, usadas para descarga simétrica. */
	private final Map<String, List<LoadedExtension>> extensionsByPlugin = new LinkedHashMap<>();

	/** Último DTO de domínio criado por plugin carregado. */
	private final Map<String, Plugin> pluginDtos = new LinkedHashMap<>();

	/** Plugins cujo stop já foi notificado neste ciclo. */
	private final Set<String> stoppedPlugins = new LinkedHashSet<>();

	/** Plugins cujo dispose já foi notificado neste ciclo. */
	private final Set<String> disposedPlugins = new LinkedHashSet<>();

	/** Plugins cujas extensões já foram descarregadas neste ciclo. */
	private final Set<String> unloadedPlugins = new LinkedHashSet<>();

	/** Porta de telemetria para auditoria de ciclo de vida; no-op por padrão. */
	private volatile TelemetryPort telemetry = TelemetryPort.noop();

	/**
	 * Cria o adapter de ciclo de vida com todas as dependências injetadas.
	 *
	 * <p>Quando {@code registry} é {@code null}, é criado um {@link ExtensionPointRegistry}
	 * vazio para evitar verificações nulas nos fluxos de carga e descarga.</p>
	 *
	 * @param pluginManager      gerenciador PF4J
	 * @param hostEnvironment    ambiente do host
	 * @param eventBus           barramento para eventos de descarga; pode ser {@code null}
	 * @param registry           registro de pontos de extensão; {@code null} cria instância vazia
	 * @param stateStore         armazenamento de estado desativado; pode ser {@code null}
	 * @param servicesProvider   provedor de serviços das extensões; pode ser {@code null}
	 * @param observerRegistrar  registrador de observers
	 * @param descriptorReader   leitor de descritor para {@code plugin.homepage}; pode ser
	 *                           {@code null}
	 */
	Pf4jLifecycleAdapter(PluginManager pluginManager, HostEnvironment hostEnvironment, EventBus eventBus,
			ExtensionPointRegistry registry, PluginStateStore stateStore, PluginServicesProvider servicesProvider,
			ObserverRegistrar observerRegistrar, PluginDescriptorReader descriptorReader) {
		this.pluginManager = pluginManager;
		this.hostEnvironment = hostEnvironment;
		this.observerRegistrar = observerRegistrar;
		this.eventBus = eventBus;
		this.registry = registry != null ? registry : new ExtensionPointRegistry();
		this.stateStore = stateStore;
		this.servicesProvider = servicesProvider;
		this.descriptorReader = descriptorReader;
	}

	/**
	 * Define a porta de telemetria usada para auditar transições de ciclo de vida.
	 *
	 * @param telemetry porta do host; {@code null} usa porta no-op
	 */
	public void setTelemetryPort(TelemetryPort telemetry) {
		this.telemetry = telemetry == null ? TelemetryPort.noop() : telemetry;
	}

	/**
	 * Emite um evento de auditoria de ciclo de vida ignorando falhas.
	 *
	 * @param action  ação (START, STOP, ENABLE, ...)
	 * @param pluginId identificador do plugin
	 * @param message mensagem descritiva
	 */
	void auditLifecycleEvent(String action, String pluginId, String message) {
		try {
			AuditEvents.emit(telemetry, AuditEvents.record(java.time.Clock.systemUTC(),
					AuditEvents.CATEGORY_LIFECYCLE, action, "plugin", pluginId, Outcome.SUCCESS, Severity.INFO,
					AuditEvents.newCorrelationId(), message, Map.of()));
		} catch (Throwable ignored) {
			// telemetria nunca interfere no ciclo de vida
		}
	}

	/**
	 * Inicializa o runtime: carrega e inicia todos os plugins via {@link PluginManager} e,
	 * em seguida, interrompe os que estão marcados como desativados no
	 * {@link PluginStateStore}.
	 *
	 * <p>Falhas ao interromper um plugin desativado são registradas como aviso e não
	 * interrompem o boot. Não há tratamento de exceção para falhas de
	 * {@code loadPlugins}/{@code startPlugins}, que seguem o comportamento do PF4J.</p>
	 */
	@Override
	public void start() {
		pluginManager.loadPlugins();
		pluginManager.startPlugins();
		for (PluginWrapper wrapper : pluginManager.getPlugins()) {
			if (isPluginDisabled(wrapper.getPluginId()) && wrapper.getPluginState() == PluginState.STARTED) {
				try {
					pluginManager.stopPlugin(wrapper.getPluginId());
				} catch (Throwable e) {
					log.warn("Falha ao impedir início do plugin desativado {}", wrapper.getPluginId(), e);
				}
			}
		}
		for (PluginWrapper wrapper : pluginManager.getPlugins()) {
			if (wrapper.getPluginState() == PluginState.STARTED) {
				auditLifecycleEvent("START", wrapper.getPluginId(), "Plugin iniciado");
			}
		}
	}

	/**
	 * Encerra todos os plugins e libera os recursos do host.
	 *
	 * <p>Captura a lista de IDs antes de parar os plugins no PF4J, pois
	 * {@code stopPlugins} pode alterar a coleção; em seguida, para cada ID, notifica stop e
	 * dispose (idempotentes) e descarrega extensões com notificação de
	 * {@link PluginUnloaded}. Por fim, remove todos os observers registrados.</p>
	 */
	@Override
	public void stop() {
		List<String> pluginIds = new ArrayList<>();
		for (PluginWrapper wrapper : pluginManager.getPlugins()) {
			pluginIds.add(wrapper.getPluginId());
		}
		pluginManager.stopPlugins();
		for (String pluginId : pluginIds) {
			fireStop(pluginId);
			fireDispose(pluginId);
			unloadExtensions(pluginId, true);
			auditLifecycleEvent("STOP", pluginId, "Plugin interrompido");
		}
		observerRegistrar.unregisterAll();
	}

	/**
	 * Para um plugin específico: se estiver {@code STARTED}, interrompe-o no PF4J, depois
	 * notifica stop e dispose e descarrega suas extensões.
	 *
	 * <p>Falhas do PF4J ao parar o plugin são registradas como aviso sem abortar a limpeza
	 * subsequente, de modo que extensões, observers, serviços e DTOs sejam sempre liberados.
	 * Os passos de notificação e descarga são idempotentes dentro do ciclo atual.</p>
	 *
	 * @param pluginId identificador do plugin
	 */
	@Override
	public void stopBundle(String pluginId) {
		PluginWrapper wrapper = pluginManager.getPlugin(pluginId);
		if (wrapper != null && wrapper.getPluginState() == PluginState.STARTED) {
			try {
				PluginState state = pluginManager.stopPlugin(pluginId);
				if (state != PluginState.STOPPED) {
					log.warn("Falha ao parar o plugin {}", pluginId);
				}
			} catch (RuntimeException e) {
				log.warn("Falha ao parar o plugin {}", pluginId, e);
			}
		}
		fireStop(pluginId);
		fireDispose(pluginId);
		unloadExtensions(pluginId, true);
		auditLifecycleEvent("STOP", pluginId, "Plugin interrompido");
	}

	/**
	 * Reinicia um plugin carregado: se estiver {@code STARTED}, executa stop/dispose/unload;
	 * em seguida, se o estado original for {@code STOPPED} ou {@code RESOLVED} e o plugin não
	 * estiver desativado, inicia-o novamente e recarrega suas extensões.
	 *
	 * <p>Se o plugin não estiver carregado no {@link PluginManager}, retorna sem efeito.
	 * O estado de início é verificado a partir do estado observado antes das operações, de
	 * modo que um plugin já parado não é submetido a um novo stop.</p>
	 *
	 * @param pluginId identificador do plugin
	 */
	@Override
	public void restartBundle(String pluginId) {
		PluginWrapper plugin = pluginManager.getPlugin(pluginId);
		if (plugin == null) {
			return;
		}
		PluginState state = plugin.getPluginState();
		if (state == PluginState.STARTED) {
			pluginManager.stopPlugin(pluginId);
			fireStop(pluginId);
			fireDispose(pluginId);
			unloadExtensions(pluginId, true);
		}
		if ((state == PluginState.STOPPED || state == PluginState.RESOLVED) && !isPluginDisabled(pluginId)) {
			pluginManager.startPlugin(pluginId);
			PluginWrapper started = pluginManager.getPlugin(pluginId);
			if (started != null) {
				loadPluginExtensions(pluginId, started, true);
			}
		}
		auditLifecycleEvent("RESTART", pluginId, "Plugin reiniciado");
	}

	/**
	 * Remove o arquivo JAR do plugin do disco e limpa sua marcação de desativado.
	 *
	 * <p>Prefere o caminho conhecido pelo {@link PluginManager}; se o plugin não estiver
	 * carregado, procura o JAR na pasta de plugins pelo {@code plugin.id}. Erros de I/O ao
	 * excluir são registrados em nível de erro e não propagados. Não descarrega o plugin do
	 * {@link PluginManager}: essa responsabilidade é do chamador (normalmente o
	 * {@link PluginInstallCoordinator}).</p>
	 *
	 * @param pluginId identificador do plugin
	 */
	@Override
	public void deleteBundle(String pluginId) {
		PluginWrapper plugin = pluginManager.getPlugin(pluginId);
		Path jarPath = null;
		if (plugin != null) {
			jarPath = plugin.getPluginPath();
		} else {
			String jar = findJarByPluginId(pluginId);
			if (jar != null) {
				jarPath = Path.of(jar);
			}
		}
		if (jarPath != null) {
			log.trace("{}: {}", pluginId, jarPath);
			try {
				Files.deleteIfExists(jarPath);
			} catch (IOException e) {
				log.error("Erro ao deletar o plugin {}", pluginId, e);
			}
		}
		removeDisabled(pluginId);
	}

	/**
	 * Desativa um plugin: se estiver iniciado, para-o via {@link #stopBundle(String)} e, em
	 * seguida, persiste a marcação de desativado no {@link PluginStateStore}.
	 *
	 * <p>Entradas nulas ou em branco são ignoradas. A operação é tolerante a plugins não
	 * carregados: nesse caso apenas a marcação é persistida, impedindo o início no próximo
	 * boot ou instalação.</p>
	 *
	 * @param pluginId identificador do plugin
	 */
	public void disablePlugin(String pluginId) {
		if (pluginId == null || pluginId.isBlank()) {
			return;
		}
		PluginWrapper plugin = pluginManager.getPlugin(pluginId);
		if (plugin != null && plugin.getPluginState() == PluginState.STARTED) {
			stopBundle(pluginId);
		}
		stateStore.disablePlugin(pluginId);
		auditLifecycleEvent("DISABLE", pluginId, "Plugin desativado");
		log.info("Plugin desativado: {}", pluginId);
	}

	/**
	 * Informa se o plugin está marcado como desativado no {@link PluginStateStore}.
	 *
	 * @param pluginId identificador do plugin
	 * @return {@code true} se o estado desativado contiver o ID; {@code false} se ativo, nulo
	 *         ou sem state store configurado
	 */
	public boolean isPluginDisabled(String pluginId) {
		return stateStore != null && stateStore.isPluginDisabled(pluginId);
	}

	/**
	 * Remove a marcação de desativado do plugin, quando houver um
	 * {@link PluginStateStore} configurado.
	 *
	 * @param pluginId identificador do plugin a reativar
	 */
	void removeDisabled(String pluginId) {
		if (stateStore != null) {
			stateStore.enablePlugin(pluginId);
		}
	}

	/**
	 * Operação de instalação não suportada por este adapter: a instalação é orquestrada pelo
	 * {@link PluginInstallCoordinator}, que depois chama os ganchos de vida desta classe.
	 *
	 * @param directoryPath caminho do plugin
	 * @param started       indicação de início após instalação
	 * @return nunca retorna normalmente
	 * @throws UnsupportedOperationException sempre, pois a operação pertence ao
	 *                                       {@link PluginInstallCoordinator}
	 */
	@Override
	public String installBundle(String directoryPath, boolean started) {
		throw new UnsupportedOperationException("installBundle é executado pelo PluginInstallCoordinator");
	}

	/**
	 * Operação de desinstalação não suportada por este adapter: a desinstalação é
	 * orquestrada pelo {@link PluginInstallCoordinator}.
	 *
	 * @param bundleId identificador do plugin
	 * @throws UnsupportedOperationException sempre, pois a operação pertence ao
	 *                                       {@link PluginInstallCoordinator}
	 */
	@Override
	public void uninstallBundle(String bundleId) {
		throw new UnsupportedOperationException("uninstallBundle é executado pelo PluginInstallCoordinator");
	}

	/**
	 * Converte todos os plugins atualmente carregados no {@link PluginManager} em DTOs de
	 * domínio, preservando a ordem retornada pelo gerenciador.
	 *
	 * @return lista de plugins carregados
	 */
	@Override
	public List<Plugin> bundles() {
		return pluginManager.getPlugins().stream().map(this::toPluginDto).toList();
	}

	/**
	 * Lista todos os plugins disponíveis: primeiro os carregados no {@link PluginManager} e,
	 * em seguida, os JARs da pasta de plugins ainda não carregados.
	 *
	 * <p>Para os JARs não carregados, lê o {@code plugin.properties} e cria um DTO com estado
	 * {@code DISABLED} quando o plugin está desativado no {@link PluginStateStore}, ou
	 * {@code NOT_LOADED} caso contrário; a homepage é preenchida a partir do descritor.
	 * Arquivos que não sejam JARs de plugin válidos são ignorados (registro em
	 * {@code TRACE}). A deduplicação por {@code plugin.id} é garantida por um
	 * {@link LinkedHashMap}. Não altera o estado do runtime.</p>
	 *
	 * @return lista de plugins disponíveis, primeiro carregados e depois detectados em disco
	 */
	@Override
	public List<Plugin> availablePlugins() {
		Map<String, Plugin> result = new LinkedHashMap<>();
		pluginManager.getPlugins().forEach(p -> result.put(p.getPluginId(), toPluginDto(p)));

		File[] files = hostEnvironment.getPluginsDir().toFile().listFiles((dir, name) -> name.endsWith(".jar"));
		if (files != null) {
			for (File file : files) {
				try {
					Properties props = readPluginProperties(file.toPath());
					String id = trimToNull(props.getProperty("plugin.id"));
					if (id != null && !result.containsKey(id)) {
						String state = isPluginDisabled(id) ? "DISABLED" : "NOT_LOADED";
						Plugin dto = new Plugin(id, props.getProperty("plugin.version"),
								com.dsg.nexusmod.osgi.PluginState.from(state),
								props.getProperty("plugin.description"));
						dto.setHomepage(trimToNull(props.getProperty("plugin.homepage")));
						result.put(id, dto);
					}
				} catch (IOException e) {
					log.trace("Ignorando arquivo que não é plugin: {}", file.getName());
				}
			}
		}
		return new ArrayList<>(result.values());
	}

	/**
	 * Solicita ao {@link PluginManager} que carregue os plugins presentes na pasta
	 * configurada, sem iniciá-los.
	 */
	@Override
	public void loadPlugins() {
		pluginManager.loadPlugins();
	}

	/**
	 * Copia um arquivo de plugin para a pasta de plugins do host, substituindo um arquivo de
	 * mesmo nome.
	 *
	 * <p>Cria o diretório de destino se necessário. Falhas de I/O são registradas em nível de
	 * erro e não propagadas (o comportamento histórico não retorna status).</p>
	 *
	 * @param canonicalPath caminho de origem do arquivo
	 */
	@Override
	public void copyInstallBundle(String canonicalPath) {
		Path sourceFile = Path.of(canonicalPath);
		Path destinationDir = hostEnvironment.getPluginsDir();
		try {
			Files.createDirectories(destinationDir);
			Path destinationFile = destinationDir.resolve(sourceFile.getFileName());
			Files.copy(sourceFile, destinationFile, StandardCopyOption.REPLACE_EXISTING);
			log.trace("Arquivo copiado com sucesso para: {}", destinationFile);
		} catch (IOException e) {
			log.error("Erro ao copiar o arquivo: {}", e.getMessage());
		}
	}

	/**
	 * Registra um handler para um tipo de extensão no {@link ExtensionPointRegistry}, para
	 * que ele seja invocado quando extensões desse tipo forem carregadas/descarregadas.
	 *
	 * @param type    tipo da extensão
	 * @param handler callback invocado com a extensão e o DTO do plugin
	 * @param <T>     tipo da extensão
	 */
	@SuppressWarnings("unchecked")
	public <T> void registerPlugin(Class<T> type, BiConsumer<T, Plugin> handler) {
		registry.register(type, handler);
	}

	/**
	 * Carrega, configura e registra todas as extensões de um plugin recém-iniciado ou
	 * recém-carregado.
	 *
	 * <p>Fluxo executado:</p>
	 * <ol>
	 *   <li>remove observers anteriores do plugin e limpa as flags de idempotência de
	 *       stop/dispose/unload, permitindo um novo ciclo de vida;</li>
	 *   <li>cria o DTO do plugin, obtém {@code PluginServices} (se houver provedor) e
	 *       percorre os tipos registrados no {@link ExtensionPointRegistry};</li>
	 *   <li>para cada tipo, descobre as extensões no PF4J via
	 *       {@code getExtensions(type, pluginId)}, define o índice de ordem no DTO, injeta os
	 *       serviços na extensão e chama o handler de carga do registro;</li>
	 *   <li>guarda as extensões em {@code extensionsByPlugin};</li>
	 *   <li>se {@code started} e o plugin não estiver desativado, injeta serviços na instância
	 *       do plugin e registra os observers das extensões.</li>
	 * </ol>
	 *
	 * <p>Quando {@code started} é {@code false}, as extensões são registradas no registro
	 * (ex.: menus/telas), mas observers não são associados. {@link ExtensionPointRegistry#load}
	 * é invocado primeiro com {@code null} para cada tipo, garantindo o processamento do
	 * tipo mesmo quando o plugin não contribui com extensões.</p>
	 *
	 * @param pluginId identificador do plugin
	 * @param wrapper  wrapper PF4J do plugin carregado
	 * @param started  indica se o plugin foi iniciado e deve receber observers
	 */
	void loadPluginExtensions(String pluginId, PluginWrapper wrapper, boolean started) {
		observerRegistrar.unregister(pluginId);
		stoppedPlugins.remove(pluginId);
		disposedPlugins.remove(pluginId);
		unloadedPlugins.remove(pluginId);
		Plugin dto = toPluginDto(wrapper);
		pluginDtos.put(pluginId, dto);
		PluginServices services = servicesProvider == null ? null : servicesProvider.servicesFor(dto);

		List<LoadedExtension> loaded = new ArrayList<>();
		Set<Class<?>> extensionTypes = new LinkedHashSet<>(registry.types());
		for (Class<?> type : extensionTypes) {
			registry.load(type, null, dto);
			List<ExtensionPoint> extensions = pluginManager.getExtensions((Class<ExtensionPoint>) type, pluginId);
			int i = 0;
			for (ExtensionPoint extension : extensions) {
				dto.setOrdem(i++);
				if (services != null && servicesProvider != null) {
					servicesProvider.configureExtension(extension, services);
				}
				loaded.add(new LoadedExtension(type, extension));
				registry.load(type, extension, dto);
			}
		}
		extensionsByPlugin.put(pluginId, loaded);

		if (started && !isPluginDisabled(pluginId)) {
			Object pluginInstance = wrapper.getPlugin();
			if (pluginInstance != null && services != null && servicesProvider != null) {
				servicesProvider.configureExtension(pluginInstance, services);
			}
			registerObservers(pluginId, loaded);
		}
		auditLifecycleEvent("LOAD", pluginId, "Plugin carregado");
	}

	/**
	 * Registra como observers do plugin as extensões carregadas e as extensões obtidas
	 * diretamente do {@link PluginManager}, deduplicando por classe.
	 *
	 * <p>O {@link ObserverRegistrar} assina apenas métodos anotados apropriadamente; a
	 * deduplicação evita assinaturas duplicadas quando uma extensão aparece nas duas fontes.</p>
	 *
	 * @param pluginId identificador do plugin
	 * @param loaded   extensões carregadas por {@link #loadPluginExtensions(String, PluginWrapper, boolean)}
	 */
	private void registerObservers(String pluginId, List<LoadedExtension> loaded) {
		Set<Class<?>> scanned = new LinkedHashSet<>();
		for (LoadedExtension entry : loaded) {
			Object extension = entry.extension();
			if (extension != null && scanned.add(extension.getClass())) {
				observerRegistrar.register(pluginId, extension);
			}
		}
		for (Object extension : pluginManager.getExtensions(pluginId)) {
			if (extension != null && scanned.add(extension.getClass())) {
				observerRegistrar.register(pluginId, extension);
			}
		}
	}

	/**
	 * Notifica o stop lógico do plugin uma única vez por ciclo de vida, descartando as
	 * extensões e a instância do plugin via {@link PluginServicesProvider}.
	 *
	 * <p>A assinatura é idempotente graças ao conjunto {@code stoppedPlugins}: chamadas
	 * repetidas são ignoradas até que o plugin seja carregado novamente. Plugins nulos são
	 * ignorados. Sem {@link PluginServicesProvider}, nada é descartado.</p>
	 *
	 * @param pluginId identificador do plugin
	 */
	void fireStop(String pluginId) {
		if (pluginId == null || !stoppedPlugins.add(pluginId)) {
			return;
		}
		if (servicesProvider != null) {
			extensionsByPlugin.getOrDefault(pluginId, List.of()).forEach(entry -> {
				if (entry.extension() != null) {
					servicesProvider.disposeExtension(entry.extension());
				}
			});
			PluginWrapper wrapper = pluginManager.getPlugin(pluginId);
			if (wrapper != null && wrapper.getPlugin() != null) {
				servicesProvider.disposeExtension(wrapper.getPlugin());
			}
		}
	}

	/**
	 * Registra de forma idempotente que o plugin entrou na fase de dispose.
	 *
	 * <p>Mantém o marcador {@code disposedPlugins} para que a semântica de descarte seja
	 * observável e consistente com {@link #fireStop(String)}; não libera recursos por si
	 * só — a limpeza efetiva ocorre em {@link #unloadExtensions(String, boolean)}.</p>
	 *
	 * @param pluginId identificador do plugin
	 */
	void fireDispose(String pluginId) {
		if (pluginId == null || !disposedPlugins.add(pluginId)) {
			return;
		}
	}

	/**
	 * Descarrega as extensões do plugin, remove seus observers, libera o escopo de serviços
	 * e, opcionalmente, publica {@link PluginUnloaded}.
	 *
	 * <p>A operação é idempotente: se o plugin já foi descarregado neste ciclo (conjunto
	 * {@code unloadedPlugins}), retorna sem efeito. O DTO usado para notificar
	 * {@link ExtensionPointRegistry#unload(Class, Object, Plugin)} é obtido do mapa
	 * {@code pluginDtos}; se ausente, tenta reconstruí-lo do {@link PluginManager} ou usa um
	 * DTO de estado {@code UNKNOWN}. Todos os passos são tolerantes à ausência dos
	 * colaboradores opcionais ({@code servicesProvider}, {@code eventBus}).</p>
	 *
	 * @param pluginId identificador do plugin
	 * @param notify   quando {@code true} e houver {@link EventBus}, publica
	 *                 {@link PluginUnloaded} ao final
	 */
	void unloadExtensions(String pluginId, boolean notify) {
		if (pluginId == null || !unloadedPlugins.add(pluginId)) {
			return;
		}
		List<LoadedExtension> loaded = extensionsByPlugin.remove(pluginId);
		Plugin dto = pluginDtos.remove(pluginId);
		if (dto == null) {
			PluginWrapper wrapper = pluginManager.getPlugin(pluginId);
			dto = wrapper != null ? toPluginDto(wrapper) : new Plugin(pluginId, null,
					com.dsg.nexusmod.osgi.PluginState.UNKNOWN, null);
		}
		if (loaded != null) {
			for (LoadedExtension entry : loaded) {
				if (entry.extension() != null) {
					registry.unload(entry.type(), entry.extension(), dto);
				}
			}
		}
		observerRegistrar.unregister(pluginId);
		if (servicesProvider != null) {
			servicesProvider.release(pluginId);
		}
		if (notify && eventBus != null) {
			eventBus.publish(new PluginUnloaded(pluginId));
		}
		auditLifecycleEvent("UNLOAD", pluginId, "Plugin descarregado");
	}

	/**
	 * Informa se o plugin possui extensões registradas no mapa interno.
	 *
	 * @param pluginId identificador do plugin
	 * @return {@code true} se houver entrada em {@code extensionsByPlugin} para o plugin
	 */
	boolean hasLoadedExtensions(String pluginId) {
		return extensionsByPlugin.containsKey(pluginId);
	}

	/**
	 * Constrói o DTO de domínio do plugin a partir do wrapper PF4J, incluindo estado, versão,
	 * descrição e homepage lida do descritor.
	 *
	 * @param wrapper wrapper do plugin no PF4J
	 * @return DTO do plugin, com homepage possivelmente {@code null}
	 */
	Plugin toPluginDto(PluginWrapper wrapper) {
		Plugin dto = new Plugin(
				wrapper.getPluginId(),
				wrapper.getDescriptor().getVersion(),
				com.dsg.nexusmod.osgi.PluginState.from(wrapper.getPluginState().name()),
				wrapper.getDescriptor().getPluginDescription());
		dto.setHomepage(descriptorReader == null ? null : descriptorReader.readHomepage(wrapper.getPluginPath()));
		return dto;
	}

	/**
	 * Localiza na pasta de plugins o JAR cujo {@code plugin.properties} declara o
	 * {@code plugin.id} informado.
	 *
	 * <p>Percorre os arquivos {@code .jar} em ordem de listagem e ignora arquivos que não
	 * sejam plugins válidos (registro em {@code TRACE}).</p>
	 *
	 * @param pluginId identificador do plugin procurado
	 * @return o caminho canônico do JAR encontrado, ou {@code null} se a pasta não existir ou
	 *         nenhum JAR corresponder
	 */
	String findJarByPluginId(String pluginId) {
		File[] files = hostEnvironment.getPluginsDir().toFile().listFiles((dir, name) -> name.endsWith(".jar"));
		if (files == null) {
			return null;
		}
		for (File file : files) {
			try {
				Properties props = readPluginProperties(file.toPath());
				if (pluginId.equals(trimToNull(props.getProperty("plugin.id")))) {
					return file.getCanonicalPath();
				}
			} catch (IOException e) {
				log.trace("Ignorando arquivo que não é plugin: {}", file.getName());
			}
		}
		return null;
	}

	/**
	 * Expõe o {@link PluginManager} compartilhado para componentes do mesmo pacote.
	 *
	 * @return o gerenciador PF4J usado por este adapter
	 */
	PluginManager pluginManager() {
		return pluginManager;
	}

	/**
	 * Expõe o ambiente do host para componentes do mesmo pacote.
	 *
	 * @return o ambiente do host
	 */
	HostEnvironment hostEnvironment() {
		return hostEnvironment;
	}

	/**
	 * Expõe o registrador de observers para componentes do mesmo pacote.
	 *
	 * @return o registrador de observers
	 */
	ObserverRegistrar observerRegistrar() {
		return observerRegistrar;
	}

	/**
	 * Expõe o barramento de eventos para componentes do mesmo pacote.
	 *
	 * @return o barramento de eventos, possivelmente {@code null}
	 */
	EventBus eventBus() {
		return eventBus;
	}

	/**
	 * Expõe o registro de pontos de extensão para componentes do mesmo pacote.
	 *
	 * @return o registro de pontos de extensão efetivo (nunca {@code null})
	 */
	ExtensionPointRegistry registry() {
		return registry;
	}
}
