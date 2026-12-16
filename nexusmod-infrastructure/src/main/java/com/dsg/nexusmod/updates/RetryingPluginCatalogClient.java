package com.dsg.nexusmod.updates;

import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decorator de {@link PluginCatalogClient} com retry e backoff exponencial nas
 * verificações do catálogo.
 *
 * <p>Estende {@link LoggingPluginCatalogClient} para manter o registro em log
 * e adiciona novas tentativas somente para falhas transitórias identificadas
 * pelo código {@link PluginUpdateErrorCode#CATALOG_UNAVAILABLE}. Outros erros
 * (XML inválido, configuração inválida, artefato inválido) não são repetidos.
 * Entre tentativas, a thread dorme {@code initialBackoffMillis} e o valor dobra
 * a cada falha; interrupções restauram o flag de interrupção da thread e
 * lançam {@link PluginUpdateException} com {@code CATALOG_UNAVAILABLE}.</p>
 */
public class RetryingPluginCatalogClient extends LoggingPluginCatalogClient {

	/** Logger de retry. */
	private static final Logger log = LoggerFactory.getLogger(RetryingPluginCatalogClient.class);

	/** Número máximo de tentativas (mínimo 1). */
	private final int maxAttempts;
	/** Espera inicial entre tentativas, em milissegundos (mínimo 0). */
	private final long initialBackoffMillis;

	/**
	 * Cria o cliente com política de retry configurável.
	 *
	 * @param settings            configurações de atualização repassadas ao
	 *                            cliente base
	 * @param maxAttempts         número máximo de tentativas (valores menores
	 *                            que 1 são elevados a 1)
	 * @param initialBackoffMillis espera inicial entre tentativas em
	 *                            milissegundos (valores negativos viram 0)
	 * @throws NullPointerException se {@code settings} for nulo
	 */
	public RetryingPluginCatalogClient(PluginUpdateSettings settings, int maxAttempts, long initialBackoffMillis) {
		super(Objects.requireNonNull(settings, "settings"));
		this.maxAttempts = Math.max(1, maxAttempts);
		this.initialBackoffMillis = Math.max(0L, initialBackoffMillis);
	}

	/**
	 * Busca o catálogo com retry e backoff exponencial apenas para falhas
	 * {@link PluginUpdateErrorCode#CATALOG_UNAVAILABLE}.
	 *
	 * @return o catálogo obtido
	 * @throws PluginUpdateException na última tentativa, em erro não
	 *                               retentável ou se a thread for interrompida
	 */
	@Override
	public PluginCatalog fetch() {
		long backoff = initialBackoffMillis;
		RuntimeException last = null;
		for (int attempt = 1; attempt <= maxAttempts; attempt++) {
			try {
				PluginCatalog catalog = super.fetch();
				if (attempt > 1) {
					log.info("Catálogo obtido na tentativa {} de {}", attempt, maxAttempts);
				}
				return catalog;
			} catch (PluginUpdateException ex) {
				last = ex;
				if (!isRetryable(ex) || attempt == maxAttempts) {
					throw ex;
				}
				log.warn("Falha ao buscar catálogo (tentativa {}/{}): {}", attempt, maxAttempts, ex.getMessage());
			}
			sleep(backoff);
			backoff *= 2;
		}
		throw last;
	}

	/**
	 * Indica se a falha do catálogo é transitória e deve ser repetida.
	 *
	 * @param ex exceção capturada
	 * @return {@code true} se o código for
	 *         {@link PluginUpdateErrorCode#CATALOG_UNAVAILABLE}
	 */
	private static boolean isRetryable(PluginUpdateException ex) {
		return ex.getErrorCode() == PluginUpdateErrorCode.CATALOG_UNAVAILABLE;
	}

	/**
	 * Dorme o tempo de backoff, ignorando valores não positivos. Se a thread
	 * for interrompida, restaura o status de interrupção e lança
	 * {@link PluginUpdateException} com código {@code CATALOG_UNAVAILABLE}.
	 *
	 * @param millis milissegundos a aguardar
	 * @throws PluginUpdateException se a espera for interrompida
	 */
	private static void sleep(long millis) {
		if (millis <= 0) {
			return;
		}
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new PluginUpdateException(PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
					"Verificação do catálogo interrompida", e);
		}
	}
}
