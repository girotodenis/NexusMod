package com.dsg.nexusmod.osgi;

import java.nio.file.Path;
import java.time.Duration;

/**
 * Harness de teste de plugins executado sob demanda. Não é chamado no
 * bootstrap da aplicação.
 */
public interface PluginTestService {

	PluginTestReport testJar(Path jarPath);

	PluginTestReport testJar(Path jarPath, Duration timeout);

	PluginTestReport testInstalled(String pluginId);

	PluginTestReport testInstalled(String pluginId, Duration timeout);
}
