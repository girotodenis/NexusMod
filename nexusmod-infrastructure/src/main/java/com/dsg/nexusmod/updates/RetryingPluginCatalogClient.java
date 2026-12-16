package com.dsg.nexusmod.updates;

import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decorator de {@link PluginCatalogClient} com retry e backoff exponencial nas
 * verificações do catálogo.
 */
public class RetryingPluginCatalogClient extends LoggingPluginCatalogClient {

	private static final Logger log = LoggerFactory.getLogger(RetryingPluginCatalogClient.class);

	private final int maxAttempts;
	private final long initialBackoffMillis;

	public RetryingPluginCatalogClient(PluginUpdateSettings settings, int maxAttempts, long initialBackoffMillis) {
		super(Objects.requireNonNull(settings, "settings"));
		this.maxAttempts = Math.max(1, maxAttempts);
		this.initialBackoffMillis = Math.max(0L, initialBackoffMillis);
	}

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

	private static boolean isRetryable(PluginUpdateException ex) {
		return ex.getErrorCode() == PluginUpdateErrorCode.CATALOG_UNAVAILABLE;
	}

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
