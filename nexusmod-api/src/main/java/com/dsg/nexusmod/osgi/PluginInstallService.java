package com.dsg.nexusmod.osgi;

import java.nio.file.Path;

/**
 * Serviço de inspeção, instalação e desinstalação de plugins com resultado
 * tipado e diagnóstico.
 */
public interface PluginInstallService {

	/**
	 * Lê e valida o descritor do plugin sem alterar o estado do
	 * {@code PluginManager}.
	 */
	PluginInspection inspect(Path jarPath);

	default PluginInstallResult install(Path jarPath) {
		return install(jarPath, PluginInstallOptions.defaults());
	}

	PluginInstallResult install(Path jarPath, PluginInstallOptions options);

	PluginUninstallResult uninstall(String pluginId);
}
