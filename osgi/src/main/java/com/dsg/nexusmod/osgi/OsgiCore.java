package com.dsg.nexusmod.osgi;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;

public class OsgiCore implements OSGiFramework, PluginInstallService {
	
	private OSGiFramework osgi;
	
	public OsgiCore(OSGiFramework osgi) {
		this.osgi = osgi;
	}

	@Override
	public void start() {
		this.osgi.start();
	}

	@Override
	public void stop() {
		this.osgi.stop();
	}

	@Override
	public String installBundle(String directoryPath, boolean started) {
		return this.osgi.installBundle(directoryPath, started);
	}	

	@Override
	public void stopBundle(String bundleId) {
		this.osgi.stopBundle(bundleId);
	}

	@Override
	public void restartBundle(String bundleId) {
		this.osgi.restartBundle(bundleId);
	}

	@Override
	public void uninstallBundle(String bundleId) {
		this.osgi.uninstallBundle(bundleId);
	}

	@Override
	public void disablePlugin(String pluginId) {
		this.osgi.disablePlugin(pluginId);
	}

	@Override
	public void enablePlugin(String pluginId) {
		this.osgi.enablePlugin(pluginId);
	}

	@Override
	public boolean isPluginDisabled(String pluginId) {
		return this.osgi.isPluginDisabled(pluginId);
	}

	@Override
	public void registerPlugin(Class classPlugin, BiConsumer putter) {
		this.osgi.registerPlugin(classPlugin, putter);
	}

	@Override
	public List<Plugin> bundles() {
		return this.osgi.bundles();
	}

	@Override
	public List<Plugin> availablePlugins() {
		return this.osgi.availablePlugins();
	}

	@Override
	public void loadPlugins() {
		this.osgi.loadPlugins();
	}

	@Override
	public void deleteBundle(String pluginId) {
		this.osgi.deleteBundle(pluginId);
	}

	@Override
	public void copyInstallBundle(String canonicalPath) {
		this.osgi.copyInstallBundle(canonicalPath);
	}

	@Override
	public <T> List<T> getExtensions(Class<T> extensionPoint, String pluginId) {
		return this.osgi.getExtensions(extensionPoint, pluginId);
	}

	@Override
	public PluginInspection inspect(Path jarPath) {
		return installer().inspect(jarPath);
	}

	@Override
	public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
		return installer().install(jarPath, options);
	}

	@Override
	public PluginUninstallResult uninstall(String pluginId) {
		return installer().uninstall(pluginId);
	}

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
