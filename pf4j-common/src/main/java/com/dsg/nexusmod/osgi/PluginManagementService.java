package com.dsg.nexusmod.osgi;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Serviço base de gerenciamento de plugins que coordena inspeção, publicação
 * atômica em {@code pluginsDir}, lock de operação e sincronização com watcher
 * e UI.
 */
public interface PluginManagementService {

	PluginInspection inspect(Path jarPath);

	default PluginInstallResult install(Path jarPath) {
		return install(jarPath, PluginInstallOptions.defaults());
	}

	PluginInstallResult install(Path jarPath, PluginInstallOptions options);

	PluginUninstallResult uninstall(String pluginId);

	/**
	 * Localiza o JAR atualmente publicado em {@code pluginsDir} para o id
	 * informado, sem carregar o plugin.
	 */
	Optional<Path> findInstalledJar(String pluginId);
}
