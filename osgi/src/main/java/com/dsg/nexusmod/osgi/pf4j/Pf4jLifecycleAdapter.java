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
import com.dsg.nexusmod.osgi.CoreResourses;
import com.dsg.nexusmod.osgi.ExtensionPointRegistry;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.ObserverRegistrar;
import com.dsg.nexusmod.osgi.OsgiPlugin;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginLifecycle;
import com.dsg.nexusmod.osgi.PluginRepository;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.osgi.PluginServicesAware;
import com.dsg.nexusmod.osgi.PluginServicesProvider;
import com.dsg.nexusmod.osgi.PluginStateStore;

import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.readPluginProperties;
import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.trimToNull;

/**
 * Operações de ciclo de vida PF4J: start/stop/load/unload de plugins,
 * extensões, observers e publicação de {@link PluginUnloaded}.
 */
public class Pf4jLifecycleAdapter implements PluginLifecycle, PluginRepository {

	private static final Logger log = LoggerFactory.getLogger(Pf4jLifecycleAdapter.class);

	record LoadedExtension(Class<?> type, Object extension) {
	}

	private final PluginManager pluginManager;
	private final HostEnvironment hostEnvironment;
	private final ObserverRegistrar observerRegistrar;
	private final EventBus eventBus;
	private final ExtensionPointRegistry registry;
	private final PluginStateStore stateStore;
	private final PluginServicesProvider servicesProvider;
	private final PluginDescriptorReader descriptorReader;

	private final Map<String, List<LoadedExtension>> extensionsByPlugin = new LinkedHashMap<>();
	private final Map<String, Plugin> pluginDtos = new LinkedHashMap<>();
	private final Set<String> stoppedPlugins = new LinkedHashSet<>();
	private final Set<String> disposedPlugins = new LinkedHashSet<>();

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
	}

	@Override
	public void stop() {
		pluginManager.stopPlugins();
		observerRegistrar.unregisterAll();
	}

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
	}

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
	}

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

	public void disablePlugin(String pluginId) {
		if (pluginId == null || pluginId.isBlank()) {
			return;
		}
		PluginWrapper plugin = pluginManager.getPlugin(pluginId);
		if (plugin != null && plugin.getPluginState() == PluginState.STARTED) {
			stopBundle(pluginId);
		}
		stateStore.disablePlugin(pluginId);
		log.info("Plugin desativado: {}", pluginId);
	}

	public boolean isPluginDisabled(String pluginId) {
		return stateStore != null && stateStore.isPluginDisabled(pluginId);
	}

	void removeDisabled(String pluginId) {
		if (stateStore != null) {
			stateStore.enablePlugin(pluginId);
		}
	}

	@Override
	public String installBundle(String directoryPath, boolean started) {
		throw new UnsupportedOperationException("installBundle é executado pelo PluginInstallCoordinator");
	}

	@Override
	public void uninstallBundle(String bundleId) {
		throw new UnsupportedOperationException("uninstallBundle é executado pelo PluginInstallCoordinator");
	}

	@Override
	public List<Plugin> bundles() {
		return pluginManager.getPlugins().stream().map(this::toPluginDto).toList();
	}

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

	@Override
	public void loadPlugins() {
		pluginManager.loadPlugins();
	}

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

	@SuppressWarnings("unchecked")
	public <T> void registerPlugin(Class<T> type, BiConsumer<T, Plugin> handler) {
		registry.register(type, handler);
	}

	void loadPluginExtensions(String pluginId, PluginWrapper wrapper, boolean started) {
		observerRegistrar.unregister(pluginId);
		stoppedPlugins.remove(pluginId);
		disposedPlugins.remove(pluginId);
		Plugin dto = toPluginDto(wrapper);
		pluginDtos.put(pluginId, dto);
		PluginServices services = servicesProvider == null ? null : servicesProvider.servicesFor(dto);

		List<LoadedExtension> loaded = new ArrayList<>();
		Set<Class<?>> extensionTypes = new LinkedHashSet<>(registry.types());
		extensionTypes.add(OsgiPlugin.class);
		for (Class<?> type : extensionTypes) {
			registry.load(type, null, dto);
			List<ExtensionPoint> extensions = pluginManager.getExtensions((Class<ExtensionPoint>) type, pluginId);
			int i = 0;
			for (ExtensionPoint extension : extensions) {
				dto.setOrdem(i++);
				if (services != null && extension instanceof PluginServicesAware aware) {
					aware.bindServices(services);
				}
				if (extension instanceof OsgiPlugin osgiPlugin) {
					configureOsgiPlugin(osgiPlugin, services, dto);
				}
				loaded.add(new LoadedExtension(type, extension));
				registry.load(type, extension, dto);
			}
		}
		extensionsByPlugin.put(pluginId, loaded);

		if (started && !isPluginDisabled(pluginId)) {
			registerObservers(pluginId, loaded);
			loaded.stream()
					.map(LoadedExtension::extension)
					.filter(OsgiPlugin.class::isInstance)
					.map(OsgiPlugin.class::cast)
					.forEach(OsgiPlugin::start);
		}
	}

	private void configureOsgiPlugin(OsgiPlugin plugin, PluginServices services, Plugin dto) {
		if (services == null) {
			return;
		}
		plugin.configure(services);
		CoreResourses legacy = servicesProvider == null
				? new CoreResourses(services.session(), null, dto, services.settings(), services.install(),
						services.environment(), services.events(), services.updates(), services.scope())
				: servicesProvider.legacyFor(dto);
		@SuppressWarnings("deprecation")
		CoreResourses legacyResources = legacy;
		plugin.load(legacyResources);
	}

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

	void fireStop(String pluginId) {
		if (pluginId == null || !stoppedPlugins.add(pluginId)) {
			return;
		}
		extensionsByPlugin.getOrDefault(pluginId, List.of()).stream()
				.map(LoadedExtension::extension)
				.filter(OsgiPlugin.class::isInstance)
				.map(OsgiPlugin.class::cast)
				.forEach(OsgiPlugin::stop);
	}

	void fireDispose(String pluginId) {
		if (pluginId == null || !disposedPlugins.add(pluginId)) {
			return;
		}
		extensionsByPlugin.getOrDefault(pluginId, List.of()).stream()
				.map(LoadedExtension::extension)
				.filter(OsgiPlugin.class::isInstance)
				.map(OsgiPlugin.class::cast)
				.forEach(OsgiPlugin::dispose);
	}

	void unloadExtensions(String pluginId, boolean notify) {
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
	}

	boolean hasLoadedExtensions(String pluginId) {
		return extensionsByPlugin.containsKey(pluginId);
	}

	Plugin toPluginDto(PluginWrapper wrapper) {
		Plugin dto = new Plugin(
				wrapper.getPluginId(),
				wrapper.getDescriptor().getVersion(),
				com.dsg.nexusmod.osgi.PluginState.from(wrapper.getPluginState().name()),
				wrapper.getDescriptor().getPluginDescription());
		dto.setHomepage(descriptorReader == null ? null : descriptorReader.readHomepage(wrapper.getPluginPath()));
		return dto;
	}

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

	PluginManager pluginManager() {
		return pluginManager;
	}

	HostEnvironment hostEnvironment() {
		return hostEnvironment;
	}

	ObserverRegistrar observerRegistrar() {
		return observerRegistrar;
	}

	EventBus eventBus() {
		return eventBus;
	}

	ExtensionPointRegistry registry() {
		return registry;
	}
}
