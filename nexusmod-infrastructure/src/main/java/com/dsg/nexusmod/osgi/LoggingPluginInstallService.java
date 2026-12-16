package com.dsg.nexusmod.osgi;

import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decorator que registra início, fim e falhas das operações de instalação de
 * plugins antes de delegar ao serviço real.
 */
public class LoggingPluginInstallService implements PluginInstallService {

	private static final Logger log = LoggerFactory.getLogger(LoggingPluginInstallService.class);

	private final PluginInstallService delegate;

	public LoggingPluginInstallService(PluginInstallService delegate) {
		if (delegate == null) {
			throw new IllegalArgumentException("delegate não pode ser nulo");
		}
		this.delegate = delegate;
	}

	@Override
	public PluginInspection inspect(Path jarPath) {
		log.info("Inspecionando plugin: {}", jarPath);
		try {
			PluginInspection result = delegate.inspect(jarPath);
			log.info("Inspeção concluída para {}: {}", jarPath, result.isValid() ? "válido" : "inválido");
			return result;
		} catch (RuntimeException e) {
			log.error("Erro ao inspecionar plugin {}", jarPath, e);
			throw e;
		}
	}

	@Override
	public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
		log.info("Instalando plugin: {}", jarPath);
		try {
			PluginInstallResult result = delegate.install(jarPath, options);
			if (result != null && result.success()) {
				log.info("Plugin instalado com sucesso: {} ({})", result.pluginId(), result.version());
			} else if (result != null) {
				log.warn("Falha ao instalar plugin {} [{}]: {}", jarPath, result.errorCode(), result.message());
			}
			return result;
		} catch (RuntimeException e) {
			log.error("Erro ao instalar plugin {}", jarPath, e);
			throw e;
		}
	}

	@Override
	public PluginUninstallResult uninstall(String pluginId) {
		log.info("Desinstalando plugin: {}", pluginId);
		try {
			PluginUninstallResult result = delegate.uninstall(pluginId);
			if (result != null && result.success()) {
				log.info("Plugin desinstalado com sucesso: {}", pluginId);
			} else if (result != null) {
				log.warn("Falha ao desinstalar plugin {}: {}", pluginId, result.message());
			}
			return result;
		} catch (RuntimeException e) {
			log.error("Erro ao desinstalar plugin {}", pluginId, e);
			throw e;
		}
	}
}
