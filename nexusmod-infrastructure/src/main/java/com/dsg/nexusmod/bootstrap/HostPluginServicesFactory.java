package com.dsg.nexusmod.bootstrap;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.dsg.nexusmod.di.ApplicationComposer;
import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.osgi.AppSettingsRepository;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginScope;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.osgi.PluginServicesProvider;
import com.dsg.nexusmod.osgi.PluginSettingsRepository;
import com.dsg.nexusmod.osgi.SqlSession;
import com.dsg.nexusmod.osgi.SimplePluginScope;
import com.dsg.nexusmod.osgi.UnitOfWork;
import com.dsg.nexusmod.settings.SqliteAppSettingsRepository;
import com.dsg.nexusmod.settings.SqlitePluginSettingsRepository;
import com.dsg.nexusmod.telemetry.TelemetryHub;
import com.dsg.nexusmod.telemetry.TelemetryPort;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.DisabledPluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateService;

/**
 * Monta e injeta os serviços do host por plugin, mantendo o escopo
 * {@link PluginScope} até o unload. Todos os getters são sempre não nulos.
 * <p>
 * Responsabilidades:
 * <ul>
 * <li>guardar o mapa de escopos {@link SimplePluginScope} por identificador de
 * plugin, criando um novo escopo sob demanda e reutilizando-o enquanto não
 * estiver fechado;</li>
 * <li>fornecer a cada plugin uma visão imutável de {@link PluginServices} com
 * configurações de plugin, configurações globais, unidade de trabalho,
 * instalação, ambiente, barramento de eventos, atualizações e escopo;</li>
 * <li>delegar a configuração e o descarte de extensões ao
 * {@link ApplicationComposer} (injeção de dependências e ciclo de vida
 * {@code @OnInit}/{@code @OnDispose});</li>
 * <li>liberar o escopo de um plugin no unload.</li>
 * </ul>
 * <p>
 * Fallbacks: quando algum serviço do host não foi configurado, esta fábrica
 * substitui silenciosamente por implementações em memória
 * ({@link InMemoryPluginSettings}, {@link InMemoryAppSettings},
 * {@link InMemorySettings}) ou por stubs ({@link MissingInstallService} e
 * {@link DisabledPluginUpdateService}), garantindo que os getters nunca
 * retornem {@code null}. Isso facilita testes e inicializações parciais, mas
 * implica que os dados não são persistidos nesses cenários.
 * <p>
 * Concorrência: os escopos são armazenados em {@link ConcurrentHashMap} e
 * criados de forma atômica com {@code compute}; campos de dependência do host
 * não são {@code volatile}, devendo ser configurados antes do uso concorrente
 * (o {@code pluginUpdateService} é {@code volatile} para permitir definição
 * posterior durante o bootstrap). As implementações em memória usam mapas
 * concorrentes.
 * <p>
 * Transações: a unidade de trabalho usa a própria {@link SqlSession} quando ela
 * implementa {@link UnitOfWork} (caso de {@code DatabaseSession}); caso
 * contrário, usa um {@link UnitOfWork} no-op que não executa operações reais.
 *
 * @see PluginServicesProvider
 * @see PluginServices
 * @see PluginScope
 * @see ApplicationComposer
 */
public class HostPluginServicesFactory implements PluginServicesProvider {

	/** Escopos ativos por identificador de plugin. */
	private final Map<String, SimplePluginScope> scopes = new ConcurrentHashMap<>();

	/** Sessão JDBC usada pela configuração de plugins e pela unidade de trabalho. */
	private SqlSession session;
	/** Serviço de configurações do host. */
	private SettingsService settingsService;
	/** Serviço de instalação de plugins do host. */
	private PluginInstallService pluginInstallService;
	/** Ambiente do host exposto aos plugins. */
	private HostEnvironment hostEnvironment = HostEnvironment.resolve();
	/** Barramento de eventos do host. */
	private EventBus eventBus;
	/** Container de DI que injeta dependências nas extensões. */
	private ApplicationComposer composer = new ApplicationComposer();
	/** Repositório de configurações por plugin, criado sob demanda. */
	private PluginSettingsRepository pluginSettings;
	/** Repositório de configurações globais, criado sob demanda. */
	private AppSettingsRepository appSettings;
	/** Unidade de trabalho compartilhada, criada sob demanda. */
	private UnitOfWork unitOfWork;
	/** Serviço de atualização exposto aos plugins; nunca nulo. */
	private volatile PluginUpdateService pluginUpdateService = new DisabledPluginUpdateService();
	/** Hub de telemetria do host; quando nulo, plugins recebem porta no-op. */
	private volatile TelemetryHub telemetryHub;

	/**
	 * Define as dependências do host que serão expostas aos plugins.
	 *
	 * @param session               sessão JDBC do host; pode ser {@code null} em
	 *                              modo degradado
	 * @param settingsService       serviço de configurações; pode ser {@code null}
	 * @param pluginInstallService  serviço de instalação; pode ser {@code null}
	 * @param hostEnvironment       ambiente do host
	 * @param eventBus              barramento de eventos do host
	 */
	public void configure(SqlSession session, SettingsService settingsService, PluginInstallService pluginInstallService,
			HostEnvironment hostEnvironment, EventBus eventBus) {
		this.session = session;
		this.settingsService = settingsService;
		this.pluginInstallService = pluginInstallService;
		this.hostEnvironment = hostEnvironment;
		this.eventBus = eventBus;
	}

	/**
	 * Define o container de DI usado para configurar e descartar extensões.
	 *
	 * @param composer container a utilizar; se {@code null}, um novo
	 *                 {@link ApplicationComposer} é criado
	 */
	public void setComposer(ApplicationComposer composer) {
		this.composer = composer != null ? composer : new ApplicationComposer();
	}

	/**
	 * Define o serviço de atualização exposto aos plugins via
	 * {@link PluginServices#updates()}.
	 *
	 * @param pluginUpdateService serviço de atualizações; se {@code null}, um
	 *                            {@link DisabledPluginUpdateService} é usado
	 */
	public void setPluginUpdateService(PluginUpdateService pluginUpdateService) {
		this.pluginUpdateService = pluginUpdateService != null ? pluginUpdateService : new DisabledPluginUpdateService();
	}

	/**
	 * Define o hub de telemetria usado para criar a porta de produção de cada
	 * plugin.
	 *
	 * @param telemetryHub hub de telemetria; {@code null} devolve porta no-op
	 */
	public void setTelemetryHub(TelemetryHub telemetryHub) {
		this.telemetryHub = telemetryHub;
	}

	/**
	 * Obtém (criando de forma preguiçosa) o repositório de configurações por
	 * plugin, usando SQLite quando há sessão ou memória caso contrário.
	 *
	 * @return repositório de configurações por plugin, nunca {@code null}
	 */
	private PluginSettingsRepository pluginSettings() {
		if (pluginSettings == null) {
			pluginSettings = session != null ? new SqlitePluginSettingsRepository(session) : new InMemoryPluginSettings();
		}
		return pluginSettings;
	}

	/**
	 * Obtém (criando de forma preguiçosa) o repositório de configurações
	 * globais, usando o serviço do host quando disponível ou memória caso
	 * contrário.
	 *
	 * @return repositório de configurações globais, nunca {@code null}
	 */
	private AppSettingsRepository appSettings() {
		if (appSettings == null) {
			appSettings = settingsService != null ? new SqliteAppSettingsRepository(settingsService) : new InMemoryAppSettings();
		}
		return appSettings;
	}

	/**
	 * Obtém (criando de forma preguiçosa) a unidade de trabalho exposta aos
	 * plugins. Se a sessão for um {@link UnitOfWork}, ela é reutilizada; caso
	 * contrário, devolve uma implementação no-op das operações transacionais.
	 *
	 * @return unidade de trabalho, nunca {@code null}
	 */
	private UnitOfWork unitOfWork() {
		if (unitOfWork == null) {
			unitOfWork = session instanceof UnitOfWork uow ? uow : new UnitOfWork() {
				/**
				 * Operação no-op: este fallback não gerencia transações reais.
				 */
				@Override
				public void begin() {
				}

				/**
				 * Operação no-op: este fallback não gerencia transações reais.
				 */
				@Override
				public void commit() {
				}

				/**
				 * Operação no-op: este fallback não gerencia transações reais.
				 */
				@Override
				public void rollback() {
				}
			};
		}
		return unitOfWork;
	}

	/**
	 * Cria ou reutiliza o escopo do plugin e devolve uma visão de
	 * {@link PluginServices} ligada a ele.
	 * <p>
	 * Se o plugin for {@code null} ou não tiver identificador, utiliza o
	 * escopo de identificador vazio. Um escopo existente só é reutilizado
	 * enquanto sua sessão não estiver fechada; caso contrário, um novo escopo é
	 * criado. A operação é atômica via {@link ConcurrentHashMap#compute}.
	 *
	 * @param plugin plugin cujos serviços serão fornecidos
	 * @return visão de serviços vinculada ao escopo ativo do plugin
	 */
	@Override
	public PluginServices servicesFor(Plugin plugin) {
		String pluginId = plugin == null || plugin.getPluginId() == null ? "" : plugin.getPluginId();
		SimplePluginScope scope = scopes.compute(pluginId, (id, existing) -> {
			if (existing != null && !existing.session().isClosed()) {
				return existing;
			}
			return new SimplePluginScope(id);
		});
		return new ServicesView(scope);
	}

	/**
	 * Configura a extensão delegando ao {@link ApplicationComposer}, que aplica
	 * injeção de dependências e executa os métodos de inicialização.
	 *
	 * @param extension instância de extensão a configurar
	 * @param services  serviços do plugin disponíveis para injeção
	 */
	@Override
	public void configureExtension(Object extension, PluginServices services) {
		composer.configureExtension(extension, services);
	}

	/**
	 * Descarta a extensão delegando ao {@link ApplicationComposer}, que executa
	 * os métodos de finalização registrados.
	 *
	 * @param extension instância de extensão a descartar
	 */
	@Override
	public void disposeExtension(Object extension) {
		composer.disposeExtension(extension);
	}

	/**
	 * Remove e fecha o escopo mantido para o plugin informado.
	 *
	 * @param pluginId identificador do plugin; se {@code null}, nada é feito
	 */
	@Override
	public void release(String pluginId) {
		if (pluginId == null) {
			return;
		}
		SimplePluginScope scope = scopes.remove(pluginId);
		if (scope != null) {
			scope.close();
		}
	}

	/**
	 * Visão de {@link PluginServices} entregue a um plugin, associada a um
	 * escopo específico. Os demais serviços são resolvidos no momento da
	 * chamada na fábrica externa, garantindo fallbacks não nulos.
	 */
	private final class ServicesView implements PluginServices {

		/** Escopo de vida do plugin ao qual esta visão está vinculada. */
		private final PluginScope scope;
		/** Porta de telemetria criada sob demanda para este escopo. */
		private volatile TelemetryPort telemetry;

		/**
		 * Cria a visão de serviços para o escopo informado.
		 *
		 * @param scope escopo ativo do plugin
		 */
		private ServicesView(PluginScope scope) {
			this.scope = scope;
		}

		/**
		 * Retorna o repositório de configurações do plugin.
		 *
		 * @return repositório de configurações por plugin, nunca {@code null}
		 */
		@Override
		public PluginSettingsRepository pluginSettings() {
			return HostPluginServicesFactory.this.pluginSettings();
		}

		/**
		 * Retorna o repositório de configurações globais da aplicação.
		 *
		 * @return repositório de configurações globais, nunca {@code null}
		 */
		@Override
		public AppSettingsRepository appSettings() {
			return HostPluginServicesFactory.this.appSettings();
		}

		/**
		 * Retorna a unidade de trabalho transacional disponível ao plugin.
		 *
		 * @return unidade de trabalho, nunca {@code null}
		 */
		@Override
		public UnitOfWork unitOfWork() {
			return HostPluginServicesFactory.this.unitOfWork();
		}

		/**
		 * Retorna o serviço de configurações do host, ou uma implementação em
		 * memória quando não configurado.
		 *
		 * @return serviço de configurações, nunca {@code null}
		 */
		@Override
		public SettingsService settings() {
			return settingsService != null ? settingsService : new InMemorySettings();
		}

		/**
		 * Retorna o serviço de instalação de plugins do host, ou um stub quando
		 * não configurado.
		 *
		 * @return serviço de instalação, nunca {@code null}
		 */
		@Override
		public PluginInstallService install() {
			return pluginInstallService != null ? pluginInstallService : new MissingInstallService();
		}

		/**
		 * Retorna o ambiente (diretórios) do host exposto ao plugin.
		 *
		 * @return ambiente do host
		 */
		@Override
		public HostEnvironment environment() {
			return hostEnvironment;
		}

		/**
		 * Retorna o barramento de eventos do host, ou um novo
		 * {@code com.dsg.ui.HostEventBus} quando não configurado.
		 *
		 * @return barramento de eventos, nunca {@code null}
		 */
		@Override
		public EventBus events() {
			return eventBus != null ? eventBus : new com.dsg.ui.HostEventBus();
		}

		/**
		 * Retorna o serviço de atualização de plugins disponível ao plugin.
		 *
		 * @return serviço de atualizações, nunca {@code null}
		 */
		@Override
		public PluginUpdateService updates() {
			return pluginUpdateService;
		}

		/**
		 * Retorna o escopo de vida deste plugin.
		 *
		 * @return escopo vinculado a esta visão de serviços
		 */
		@Override
		public PluginScope scope() {
			return scope;
		}

		/**
		 * Retorna a porta de telemetria vinculada ao plugin/sessão deste escopo, ou
		 * uma porta no-op quando o hub não foi configurado.
		 *
		 * @return porta de telemetria; nunca {@code null}
		 */
		@Override
		public TelemetryPort telemetry() {
			TelemetryPort current = telemetry;
			if (current != null) {
				return current;
			}
			TelemetryHub hub = HostPluginServicesFactory.this.telemetryHub;
			if (hub == null) {
				return TelemetryPort.noop();
			}
			String sessionId = scope.session() == null ? "" : scope.session().pluginId();
			current = hub.producerPort(sessionId, sessionId);
			telemetry = current;
			return current;
		}
	}

	/**
	 * Fallback em memória de {@link PluginSettingsRepository}, usado quando não
	 * há sessão JDBC configurada. Os dados vivem apenas enquanto a fábrica
	 * existir e são seguros para acesso concorrente.
	 */
	private static final class InMemoryPluginSettings implements PluginSettingsRepository {
		/** Mapa de pluginId para mapa de chave/valor. */
		private final Map<String, Map<String, String>> values = new ConcurrentHashMap<>();

		/**
		 * Lê uma configuração do plugin em memória.
		 *
		 * @param pluginId     namespace do plugin
		 * @param key          chave da configuração
		 * @param defaultValue valor retornado quando ausente
		 * @return valor armazenado ou {@code defaultValue}
		 */
		@Override
		public String get(String pluginId, String key, String defaultValue) {
			return values.getOrDefault(pluginId, Map.of()).getOrDefault(key, defaultValue);
		}

		/**
		 * Grava uma configuração do plugin em memória, criando o mapa interno do
		 * plugin se necessário.
		 *
		 * @param pluginId namespace do plugin
		 * @param key      chave da configuração
		 * @param value    valor a armazenar
		 */
		@Override
		public void set(String pluginId, String key, String value) {
			values.computeIfAbsent(pluginId, id -> new ConcurrentHashMap<>()).put(key, value);
		}

		/**
		 * Retorna uma cópia de todas as configurações do plugin.
		 *
		 * @param pluginId namespace do plugin
		 * @return cópia ordenada das chaves e valores do plugin
		 */
		@Override
		public Map<String, String> getAll(String pluginId) {
			return new LinkedHashMap<>(values.getOrDefault(pluginId, Map.of()));
		}
	}

	/**
	 * Fallback em memória de {@link AppSettingsRepository}, usado quando não há
	 * serviço de configurações configurado. Os dados não são persistidos e o
	 * acesso é seguro para concorrência.
	 */
	private static final class InMemoryAppSettings implements AppSettingsRepository {
		/** Mapa global de chave/valor em memória. */
		private final Map<String, String> values = new ConcurrentHashMap<>();

		/**
		 * Lê uma chave global em memória.
		 *
		 * @param key          chave da configuração
		 * @param defaultValue valor retornado quando ausente
		 * @return valor armazenado ou {@code defaultValue}
		 */
		@Override
		public String get(String key, String defaultValue) {
			return values.getOrDefault(key, defaultValue);
		}

		/**
		 * Procura uma chave global em memória.
		 *
		 * @param key chave da configuração
		 * @return valor encontrado, ou {@link java.util.Optional#empty()} se
		 *         ausente
		 */
		@Override
		public java.util.Optional<String> find(String key) {
			return java.util.Optional.ofNullable(values.get(key));
		}

		/**
		 * Grava uma chave global em memória.
		 *
		 * @param key   chave da configuração
		 * @param value valor a armazenar
		 */
		@Override
		public void set(String key, String value) {
			values.put(key, value);
		}
	}

	/**
	 * Fallback em memória de {@link SettingsService}, usado quando o serviço
	 * real não foi configurado. Não persiste dados nem contribuintes de UI.
	 */
	private static final class InMemorySettings implements SettingsService {
		/** Mapa de namespace para mapa de chave/valor. */
		private final Map<String, Map<String, String>> values = new ConcurrentHashMap<>();

		/**
		 * Lê uma configuração do namespace em memória.
		 *
		 * @param pluginId     namespace
		 * @param key          chave da configuração
		 * @param defaultValue valor retornado quando ausente
		 * @return valor armazenado ou {@code defaultValue}
		 */
		@Override
		public String get(String pluginId, String key, String defaultValue) {
			return values.getOrDefault(pluginId, Map.of()).getOrDefault(key, defaultValue);
		}

		/**
		 * Grava uma configuração no namespace em memória.
		 *
		 * @param pluginId namespace
		 * @param key      chave da configuração
		 * @param value    valor a armazenar
		 */
		@Override
		public void set(String pluginId, String key, String value) {
			values.computeIfAbsent(pluginId, id -> new ConcurrentHashMap<>()).put(key, value);
		}

		/**
		 * Retorna uma cópia das configurações do namespace.
		 *
		 * @param pluginId namespace
		 * @return cópia ordenada das chaves e valores
		 */
		@Override
		public Map<String, String> getAll(String pluginId) {
			return new LinkedHashMap<>(values.getOrDefault(pluginId, Map.of()));
		}

		/**
		 * Não faz nada: este fallback não mantém contribuintes de configuração.
		 *
		 * @param contributor contribuinte ignorado
		 */
		@Override
		public void register(com.dsg.nexusmod.ui.SettingsContributor contributor) {
		}

		/**
		 * Retorna uma lista vazia de contribuintes.
		 *
		 * @return lista imutável vazia
		 */
		@Override
		public java.util.List<com.dsg.nexusmod.ui.SettingsContributor> getContributors() {
			return java.util.List.of();
		}
	}

	/**
	 * Stub de {@link PluginInstallService} usado quando o serviço real não foi
	 * configurado. Todas as operações retornam {@code null} e não alteram
	 * estado, servindo apenas para preservar o contrato de não nulo de
	 * {@link PluginServices#install()}.
	 */
	private static final class MissingInstallService implements PluginInstallService {
		/**
		 * Não realiza inspeção e retorna {@code null}.
		 *
		 * @param jarPath caminho do JAR (ignorado)
		 * @return sempre {@code null}
		 */
		@Override
		public com.dsg.nexusmod.osgi.PluginInspection inspect(java.nio.file.Path jarPath) {
			return null;
		}

		/**
		 * Não realiza instalação e retorna {@code null}.
		 *
		 * @param jarPath caminho do JAR (ignorado)
		 * @param options opções de instalação (ignoradas)
		 * @return sempre {@code null}
		 */
		@Override
		public com.dsg.nexusmod.osgi.PluginInstallResult install(java.nio.file.Path jarPath,
				com.dsg.nexusmod.osgi.PluginInstallOptions options) {
			return null;
		}

		/**
		 * Não realiza desinstalação e retorna {@code null}.
		 *
		 * @param pluginId identificador do plugin (ignorado)
		 * @return sempre {@code null}
		 */
		@Override
		public com.dsg.nexusmod.osgi.PluginUninstallResult uninstall(String pluginId) {
			return null;
		}
	}
}
