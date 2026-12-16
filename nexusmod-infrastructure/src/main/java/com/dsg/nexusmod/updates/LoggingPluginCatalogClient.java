package com.dsg.nexusmod.updates;

import java.net.http.HttpClient;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decorator de log para {@link PluginCatalogClient}. A ordem padrão da cadeia
 * é {@code Retrying -> Logging -> PluginCatalogClient real}.
 */
public class LoggingPluginCatalogClient extends PluginCatalogClient {

	private static final Logger log = LoggerFactory.getLogger(LoggingPluginCatalogClient.class);

	public LoggingPluginCatalogClient(PluginUpdateSettings settings) {
		super(settings);
	}

	public LoggingPluginCatalogClient(PluginUpdateSettings settings, HttpClient httpClient) {
		super(settings, httpClient);
	}

	public LoggingPluginCatalogClient(PluginUpdateSettings settings, HttpClient httpClient,
			Duration requestTimeout, int maxBodyBytes, boolean allowInsecureHttp) {
		super(settings, httpClient, requestTimeout, maxBodyBytes, allowInsecureHttp);
	}

	@Override
	public PluginCatalog fetch() {
		log.info("Consultando catálogo de plugins");
		try {
			PluginCatalog catalog = super.fetch();
			log.info("Catálogo consultado com {} entradas", catalog.releases().size());
			return catalog;
		} catch (RuntimeException e) {
			log.warn("Falha ao consultar catálogo de plugins: {}", e.getMessage());
			throw e;
		}
	}
}
