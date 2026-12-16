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
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.DisabledPluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateService;

/**
 * Monta e injeta os serviços do host por plugin, mantendo o escopo
 * {@link PluginScope} até o unload. Todos os getters são sempre não nulos.
 */
public class HostPluginServicesFactory implements PluginServicesProvider {

	private final Map<String, SimplePluginScope> scopes = new ConcurrentHashMap<>();

	private SqlSession session;
	private SettingsService settingsService;
	private PluginInstallService pluginInstallService;
	private HostEnvironment hostEnvironment = HostEnvironment.resolve();
	private EventBus eventBus;
	private ApplicationComposer composer = new ApplicationComposer();
	private PluginSettingsRepository pluginSettings;
	private AppSettingsRepository appSettings;
	private UnitOfWork unitOfWork;
	private volatile PluginUpdateService pluginUpdateService = new DisabledPluginUpdateService();

	public void configure(SqlSession session, SettingsService settingsService, PluginInstallService pluginInstallService,
			HostEnvironment hostEnvironment, EventBus eventBus) {
		this.session = session;
		this.settingsService = settingsService;
		this.pluginInstallService = pluginInstallService;
		this.hostEnvironment = hostEnvironment;
		this.eventBus = eventBus;
	}

	public void setComposer(ApplicationComposer composer) {
		this.composer = composer != null ? composer : new ApplicationComposer();
	}

	public void setPluginUpdateService(PluginUpdateService pluginUpdateService) {
		this.pluginUpdateService = pluginUpdateService != null ? pluginUpdateService : new DisabledPluginUpdateService();
	}

	private PluginSettingsRepository pluginSettings() {
		if (pluginSettings == null) {
			pluginSettings = session != null ? new SqlitePluginSettingsRepository(session) : new InMemoryPluginSettings();
		}
		return pluginSettings;
	}

	private AppSettingsRepository appSettings() {
		if (appSettings == null) {
			appSettings = settingsService != null ? new SqliteAppSettingsRepository(settingsService) : new InMemoryAppSettings();
		}
		return appSettings;
	}

	private UnitOfWork unitOfWork() {
		if (unitOfWork == null) {
			unitOfWork = session instanceof UnitOfWork uow ? uow : new UnitOfWork() {
				@Override
				public void begin() {
				}

				@Override
				public void commit() {
				}

				@Override
				public void rollback() {
				}
			};
		}
		return unitOfWork;
	}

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

	@Override
	public void configureExtension(Object extension, PluginServices services) {
		composer.configureExtension(extension, services);
	}

	@Override
	public void disposeExtension(Object extension) {
		composer.disposeExtension(extension);
	}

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

	private final class ServicesView implements PluginServices {

		private final PluginScope scope;

		private ServicesView(PluginScope scope) {
			this.scope = scope;
		}

		@Override
		public PluginSettingsRepository pluginSettings() {
			return HostPluginServicesFactory.this.pluginSettings();
		}

		@Override
		public AppSettingsRepository appSettings() {
			return HostPluginServicesFactory.this.appSettings();
		}

		@Override
		public UnitOfWork unitOfWork() {
			return HostPluginServicesFactory.this.unitOfWork();
		}

		@Override
		public SettingsService settings() {
			return settingsService != null ? settingsService : new InMemorySettings();
		}

		@Override
		public PluginInstallService install() {
			return pluginInstallService != null ? pluginInstallService : new MissingInstallService();
		}

		@Override
		public HostEnvironment environment() {
			return hostEnvironment;
		}

		@Override
		public EventBus events() {
			return eventBus != null ? eventBus : new com.dsg.ui.HostEventBus();
		}

		@Override
		public PluginUpdateService updates() {
			return pluginUpdateService;
		}

		@Override
		public PluginScope scope() {
			return scope;
		}
	}

	private static final class InMemoryPluginSettings implements PluginSettingsRepository {
		private final Map<String, Map<String, String>> values = new ConcurrentHashMap<>();

		@Override
		public String get(String pluginId, String key, String defaultValue) {
			return values.getOrDefault(pluginId, Map.of()).getOrDefault(key, defaultValue);
		}

		@Override
		public void set(String pluginId, String key, String value) {
			values.computeIfAbsent(pluginId, id -> new ConcurrentHashMap<>()).put(key, value);
		}

		@Override
		public Map<String, String> getAll(String pluginId) {
			return new LinkedHashMap<>(values.getOrDefault(pluginId, Map.of()));
		}
	}

	private static final class InMemoryAppSettings implements AppSettingsRepository {
		private final Map<String, String> values = new ConcurrentHashMap<>();

		@Override
		public String get(String key, String defaultValue) {
			return values.getOrDefault(key, defaultValue);
		}

		@Override
		public java.util.Optional<String> find(String key) {
			return java.util.Optional.ofNullable(values.get(key));
		}

		@Override
		public void set(String key, String value) {
			values.put(key, value);
		}
	}

	private static final class InMemorySettings implements SettingsService {
		private final Map<String, Map<String, String>> values = new ConcurrentHashMap<>();

		@Override
		public String get(String pluginId, String key, String defaultValue) {
			return values.getOrDefault(pluginId, Map.of()).getOrDefault(key, defaultValue);
		}

		@Override
		public void set(String pluginId, String key, String value) {
			values.computeIfAbsent(pluginId, id -> new ConcurrentHashMap<>()).put(key, value);
		}

		@Override
		public Map<String, String> getAll(String pluginId) {
			return new LinkedHashMap<>(values.getOrDefault(pluginId, Map.of()));
		}

		@Override
		public void register(com.dsg.nexusmod.ui.SettingsContributor contributor) {
		}

		@Override
		public java.util.List<com.dsg.nexusmod.ui.SettingsContributor> getContributors() {
			return java.util.List.of();
		}
	}

	private static final class MissingInstallService implements PluginInstallService {
		@Override
		public com.dsg.nexusmod.osgi.PluginInspection inspect(java.nio.file.Path jarPath) {
			return null;
		}

		@Override
		public com.dsg.nexusmod.osgi.PluginInstallResult install(java.nio.file.Path jarPath,
				com.dsg.nexusmod.osgi.PluginInstallOptions options) {
			return null;
		}

		@Override
		public com.dsg.nexusmod.osgi.PluginUninstallResult uninstall(String pluginId) {
			return null;
		}
	}
}
