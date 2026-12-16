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
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.ui.HostEventBus;

/**
 * Façade do adaptador PF4J mantida durante a transição.
 *
 * @deprecated use {@link Pf4jLifecycleAdapter}, {@link PluginInstallCoordinator},
 *             {@link PluginDependencyResolver}, {@link PluginDescriptorReader} e
 *             {@link Pf4jPluginStateStore} diretamente.
 */
@Deprecated
public class Pf4jOSGiAdapter implements PluginRuntime, PluginInstallService {

	private final PluginManager pluginManager;
	private final Pf4jPluginStateStore stateStore;
	private final PluginDescriptorReader descriptorReader;
	private final Pf4jLifecycleAdapter lifecycle;
	private final PluginInstallCoordinator coordinator;

	public Pf4jOSGiAdapter() {
		this(null, HostEnvironment.resolve(), null, new ExtensionPointRegistry(), null);
	}

	public Pf4jOSGiAdapter(SettingsService settingsService) {
		this(settingsService, HostEnvironment.resolve(), null, new ExtensionPointRegistry(), null);
	}

	public Pf4jOSGiAdapter(SettingsService settingsService, HostEnvironment hostEnvironment) {
		this(settingsService, hostEnvironment, null, new ExtensionPointRegistry(), null);
	}

	public Pf4jOSGiAdapter(SettingsService settingsService, HostEnvironment hostEnvironment, EventBus eventBus) {
		this(settingsService, hostEnvironment, eventBus, new ExtensionPointRegistry(), null);
	}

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

	@Override
	public void start() {
		lifecycle.start();
	}

	@Override
	public void stop() {
		lifecycle.stop();
	}

	@Override
	public String installBundle(String directoryPath, boolean started) {
		return coordinator.installBundle(directoryPath, started);
	}

	@Override
	public void stopBundle(String bundleId) {
		lifecycle.stopBundle(bundleId);
	}

	@Override
	public void restartBundle(String bundleId) {
		lifecycle.restartBundle(bundleId);
	}

	@Override
	public void uninstallBundle(String bundleId) {
		PluginUninstallResult result = coordinator.uninstall(bundleId);
		if (!result.success()) {
			org.slf4j.LoggerFactory.getLogger(Pf4jOSGiAdapter.class)
					.warn("Falha ao desinstalar o plugin {} [{}]: {}", bundleId, result.errorCode(), result.message());
		}
	}

	@Override
	public void disablePlugin(String pluginId) {
		lifecycle.disablePlugin(pluginId);
	}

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
	}

	@Override
	public boolean isPluginDisabled(String pluginId) {
		return lifecycle.isPluginDisabled(pluginId);
	}

	@Override
	public <T> void registerPlugin(Class<T> type, BiConsumer<T, Plugin> handler) {
		lifecycle.registerPlugin(type, handler);
	}

	@Override
	public List<Plugin> bundles() {
		return lifecycle.bundles();
	}

	@Override
	public List<Plugin> availablePlugins() {
		return lifecycle.availablePlugins();
	}

	@Override
	public void loadPlugins() {
		lifecycle.loadPlugins();
	}

	@Override
	public void deleteBundle(String pluginId) {
		lifecycle.deleteBundle(pluginId);
	}

	@Override
	public void copyInstallBundle(String canonicalPath) {
		lifecycle.copyInstallBundle(canonicalPath);
	}

	@Override
	public PluginInspection inspect(Path jarPath) {
		return coordinator.inspect(jarPath);
	}

	@Override
	public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
		return coordinator.install(jarPath, options);
	}

	@Override
	public PluginUninstallResult uninstall(String pluginId) {
		return coordinator.uninstall(pluginId);
	}

	public static Properties getPluginProperties(Path pluginPath) {
		return PluginDescriptorReader.getPluginProperties(pluginPath);
	}
}
