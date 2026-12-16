package com.dsg.nexusmod.updates;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decorator que registra início, fim e erros das operações do serviço de
 * atualização.
 */
public class LoggingPluginUpdateService implements PluginUpdateService {

	private static final Logger log = LoggerFactory.getLogger(LoggingPluginUpdateService.class);

	private final PluginUpdateService delegate;

	public LoggingPluginUpdateService(PluginUpdateService delegate) {
		if (delegate == null) {
			throw new IllegalArgumentException("delegate não pode ser nulo");
		}
		this.delegate = delegate;
	}

	@Override
	public String defaultCatalogUrl() {
		return delegate.defaultCatalogUrl();
	}

	@Override
	public String getCatalogUrl() {
		return delegate.getCatalogUrl();
	}

	@Override
	public void setCatalogUrl(String url) {
		log.info("Atualizando URL do catálogo de plugins: {}", url);
		try {
			delegate.setCatalogUrl(url);
			log.info("URL do catálogo de plugins atualizada");
		} catch (RuntimeException e) {
			log.error("Falha ao atualizar URL do catálogo de plugins", e);
			throw e;
		}
	}

	@Override
	public void start() {
		log.info("Iniciando serviço de atualização de plugins");
		delegate.start();
	}

	@Override
	public CompletableFuture<Void> checkForUpdates(boolean manual) {
		log.info("Verificação de atualizações iniciada (manual={})", manual);
		CompletableFuture<Void> future = delegate.checkForUpdates(manual);
		if (future != null) {
			future.whenComplete((ignored, error) -> {
				if (error != null) {
					log.warn("Verificação de atualizações falhou (manual={}): {}", manual, error.getMessage());
				} else {
					log.info("Verificação de atualizações concluída (manual={})", manual);
				}
			});
		}
		return future;
	}

	@Override
	public PluginUpdateStatus statusOf(String pluginId) {
		return delegate.statusOf(pluginId);
	}

	@Override
	public Map<String, PluginUpdateStatus> statuses() {
		return delegate.statuses();
	}

	@Override
	public void addListener(Consumer<PluginUpdateStatus> listener) {
		delegate.addListener(listener);
	}

	@Override
	public void removeListener(Consumer<PluginUpdateStatus> listener) {
		delegate.removeListener(listener);
	}

	@Override
	public CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress) {
		log.info("Atualização do plugin {} iniciada", pluginId);
		return track(delegate.update(pluginId, progress), "atualização", pluginId);
	}

	@Override
	public CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress) {
		log.info("Instalação do plugin {} iniciada", pluginId);
		return track(delegate.install(pluginId, progress), "instalação", pluginId);
	}

	@Override
	public CompletableFuture<Void> rollback(String pluginId, String targetVersion) {
		log.info("Rollback do plugin {} para {} iniciado", pluginId, targetVersion);
		return track(delegate.rollback(pluginId, targetVersion), "rollback", pluginId);
	}

	@Override
	public List<String> rollbackVersions(String pluginId) {
		return delegate.rollbackVersions(pluginId);
	}

	@Override
	public void close() {
		log.info("Encerrando serviço de atualização de plugins");
		delegate.close();
	}

	private static CompletableFuture<Void> track(CompletableFuture<Void> future, String operation, String pluginId) {
		if (future == null) {
			return null;
		}
		return future.whenComplete((ignored, error) -> {
			if (error != null) {
				log.warn("Falha na {} do plugin {}: {}", operation, pluginId, error.getMessage());
			} else {
				log.info("{} do plugin {} concluída", operation, pluginId);
			}
		});
	}
}
