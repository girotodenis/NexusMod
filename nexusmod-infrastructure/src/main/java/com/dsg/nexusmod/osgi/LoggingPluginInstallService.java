package com.dsg.nexusmod.osgi;

import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decorator que registra início, fim e falhas das operações de instalação de
 * plugins antes de delegar ao serviço real.
 * <p>
 * É uma camada transparente de observabilidade: não altera o resultado nem o
 * fluxo de exceções do {@link PluginInstallService} decorado, apenas emite
 * logs em nível {@code INFO}/{@code WARN} para resultados esperados e
 * {@code ERROR} para exceções de runtime. É normalmente montado por
 * {@link DecoratorChain#wrap(PluginInstallService)} abaixo da camada de retry.
 * <p>
 * A classe não mantém estado mutável próprio; a thread-safety depende do
 * serviço delegado.
 *
 * @see DecoratorChain
 * @see RetryingPluginInstallService
 */
public class LoggingPluginInstallService implements PluginInstallService {

	private static final Logger log = LoggerFactory.getLogger(LoggingPluginInstallService.class);

	/** Serviço real ao qual as operações são delegadas após o log. */
	private final PluginInstallService delegate;

	/**
	 * Cria o decorator de log sobre um serviço de instalação real.
	 *
	 * @param delegate serviço a decorar; não pode ser {@code null}
	 * @throws IllegalArgumentException se {@code delegate} for {@code null}
	 */
	public LoggingPluginInstallService(PluginInstallService delegate) {
		if (delegate == null) {
			throw new IllegalArgumentException("delegate não pode ser nulo");
		}
		this.delegate = delegate;
	}

	/**
	 * Registra o início e o resultado da inspeção do JAR e delega a execução ao
	 * serviço real.
	 *
	 * @param jarPath caminho do JAR do plugin a inspecionar
	 * @return a inspeção produzida pelo serviço real
	 * @throws RuntimeException se o serviço real falhar; a exceção é registrada
	 *                          em log e repropagada sem modificação
	 */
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

	/**
	 * Registra o início, o sucesso ou a falha lógica da instalação e delega a
	 * execução ao serviço real.
	 *
	 * @param jarPath caminho do JAR do plugin a instalar
	 * @param options opções de instalação aplicadas pelo serviço real
	 * @return o resultado da instalação produzido pelo serviço real
	 * @throws RuntimeException se o serviço real lançar falha de runtime; a
	 *                          exceção é registrada em log e repropagada
	 */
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

	/**
	 * Registra o início, o sucesso ou a falha lógica da desinstalação e delega a
	 * execução ao serviço real.
	 *
	 * @param pluginId identificador do plugin a desinstalar
	 * @return o resultado da desinstalação produzido pelo serviço real
	 * @throws RuntimeException se o serviço real lançar falha de runtime; a
	 *                          exceção é registrada em log e repropagada
	 */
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
