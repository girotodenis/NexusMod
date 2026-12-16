package com.dsg.nexusmod.osgi;

import java.nio.file.Path;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decorator de {@link PluginInstallService} com retry para falhas transitórias
 * de runtime lançadas pelo serviço real.
 * <p>
 * Apenas exceções {@link RuntimeException} disparam nova tentativa; resultados
 * negativos tipados (por exemplo {@code PluginInstallResult} com
 * {@code success() == false}) são devolvidos imediatamente ao chamador, pois
 * representam falhas de negócio já diagnosticadas. O intervalo entre tentativas
 * cresce linearmente: {@code backoffMillis * tentativa}. A execução é síncrona
 * e bloqueante na thread chamadora, incluindo as pausas de espera.
 * <p>
 * É normalmente a camada mais externa montada por
 * {@link DecoratorChain#wrap(PluginInstallService)}.
 *
 * @see DecoratorChain
 * @see LoggingPluginInstallService
 */
public class RetryingPluginInstallService implements PluginInstallService {

	private static final Logger log = LoggerFactory.getLogger(RetryingPluginInstallService.class);

	/** Serviço real cujas operações serão repetidas em caso de falha. */
	private final PluginInstallService delegate;
	/** Número máximo de tentativas por operação (mínimo 1). */
	private final int maxAttempts;
	/** Intervalo base de espera entre tentativas, em milissegundos. */
	private final long backoffMillis;

	/**
	 * Cria o decorator com os padrões de 3 tentativas e backoff base de 50 ms.
	 *
	 * @param delegate serviço real a decorar; não pode ser {@code null}
	 * @throws NullPointerException se {@code delegate} for {@code null}
	 */
	public RetryingPluginInstallService(PluginInstallService delegate) {
		this(delegate, 3, 50L);
	}

	/**
	 * Cria o decorator com política de retry configurável.
	 *
	 * @param delegate      serviço real a decorar; não pode ser {@code null}
	 * @param maxAttempts   número máximo de tentativas; valores menores que 1
	 *                      são normalizados para 1
	 * @param backoffMillis espera base entre tentativas em milissegundos;
	 *                      valores negativos são normalizados para 0
	 * @throws NullPointerException se {@code delegate} for {@code null}
	 */
	public RetryingPluginInstallService(PluginInstallService delegate, int maxAttempts, long backoffMillis) {
		this.delegate = Objects.requireNonNull(delegate, "delegate");
		this.maxAttempts = Math.max(1, maxAttempts);
		this.backoffMillis = Math.max(0L, backoffMillis);
	}

	/**
	 * Executa a inspeção do JAR com retry em falhas de runtime.
	 *
	 * @param jarPath caminho do JAR do plugin
	 * @return a inspeção retornada pelo serviço real
	 * @throws RuntimeException a última exceção após esgotar as tentativas, ou
	 *                          {@link IllegalStateException} se a espera for
	 *                          interrompida
	 */
	@Override
	public PluginInspection inspect(Path jarPath) {
		return retry("inspect", () -> delegate.inspect(jarPath));
	}

	/**
	 * Executa a instalação do plugin com retry em falhas de runtime.
	 *
	 * @param jarPath caminho do JAR do plugin
	 * @param options opções de instalação
	 * @return o resultado da instalação retornado pelo serviço real
	 * @throws RuntimeException a última exceção após esgotar as tentativas, ou
	 *                          {@link IllegalStateException} se a espera for
	 *                          interrompida
	 */
	@Override
	public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
		return retry("install", () -> delegate.install(jarPath, options));
	}

	/**
	 * Executa a desinstalação do plugin com retry em falhas de runtime.
	 *
	 * @param pluginId identificador do plugin
	 * @return o resultado da desinstalação retornado pelo serviço real
	 * @throws RuntimeException a última exceção após esgotar as tentativas, ou
	 *                          {@link IllegalStateException} se a espera for
	 *                          interrompida
	 */
	@Override
	public PluginUninstallResult uninstall(String pluginId) {
		return retry("uninstall", () -> delegate.uninstall(pluginId));
	}

	/**
	 * Executa uma chamada genérica com política de retry e backoff linear entre
	 * tentativas.
	 *
	 * @param <T>       tipo do resultado da operação
	 * @param operation nome da operação, usado apenas nos logs
	 * @param call      chamada a ser repetida
	 * @return o resultado da primeira tentativa bem-sucedida
	 * @throws RuntimeException a exceção da última tentativa, se todas falharem
	 */
	private <T> T retry(String operation, java.util.function.Supplier<T> call) {
		RuntimeException last = null;
		for (int attempt = 1; attempt <= maxAttempts; attempt++) {
			try {
				return call.get();
			} catch (RuntimeException e) {
				last = e;
				if (attempt == maxAttempts) {
					break;
				}
				log.warn("Falha em {} (tentativa {}/{}): {}", operation, attempt, maxAttempts, e.getMessage());
				sleep(backoffMillis * attempt);
			}
		}
		throw last;
	}

	/**
	 * Dorme pelo tempo indicado respeitando interrupções da thread.
	 *
	 * @param millis tempo de espera em milissegundos; valores não positivos
	 *               retornam imediatamente
	 * @throws IllegalStateException se a thread for interrompida durante a
	 *                               espera, com a flag de interrupção
	 *                               restaurada
	 */
	private static void sleep(long millis) {
		if (millis <= 0) {
			return;
		}
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Retry interrompido", e);
		}
	}
}
