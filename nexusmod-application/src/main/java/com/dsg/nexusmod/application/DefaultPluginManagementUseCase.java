package com.dsg.nexusmod.application;

import java.util.List;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.di.Service;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginRepository;
import com.dsg.nexusmod.osgi.PluginStateStore;

/**
 * Implementação padrão do use-case de gerenciamento de plugins, apoiada apenas
 * nos ports de repositório/estado e no serviço de instalação.
 */
@Service
public class DefaultPluginManagementUseCase implements PluginManagementUseCase {

	private final PluginRepository repository;
	private final PluginStateStore stateStore;
	private final PluginInstallService installService;

	@Inject
	public DefaultPluginManagementUseCase(PluginRepository repository, PluginStateStore stateStore,
			PluginInstallService installService) {
		this.repository = repository;
		this.stateStore = stateStore;
		this.installService = installService;
	}

	@Override
	public List<Plugin> bundles() {
		return repository.bundles();
	}

	@Override
	public List<Plugin> availablePlugins() {
		return repository.availablePlugins();
	}

	@Override
	public void copyInstallBundle(String canonicalPath) {
		repository.copyInstallBundle(canonicalPath);
	}

	@Override
	public void disablePlugin(String pluginId) {
		stateStore.disablePlugin(pluginId);
	}

	@Override
	public void enablePlugin(String pluginId) {
		stateStore.enablePlugin(pluginId);
	}

	@Override
	public boolean isPluginDisabled(String pluginId) {
		return stateStore.isPluginDisabled(pluginId);
	}

	@Override
	public void deleteBundle(String pluginId) {
		repository.deleteBundle(pluginId);
	}

	@Override
	public PluginInstallService installService() {
		return installService;
	}
}
