package com.dsg.nexusmod.updates;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decorator de {@link PluginUpdateService} com retry em falhas síncronas das
 * operações de atualização.
 */
public class RetryingPluginUpdateService implements PluginUpdateService {

	private static final Logger log = LoggerFactory.getLogger(RetryingPluginUpdateService.class);

	private final PluginUpdateService delegate;
	private final int maxAttempts;

	public RetryingPluginUpdateService(PluginUpdateService delegate) {
		this(delegate, 3);
	}

	public RetryingPluginUpdateService(PluginUpdateService delegate, int maxAttempts) {
		this.delegate = Objects.requireNonNull(delegate, "delegate");
		this.maxAttempts = Math.max(1, maxAttempts);
	}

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
			}
		}
		throw last;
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
		retry("setCatalogUrl", () -> {
			delegate.setCatalogUrl(url);
			return null;
		});
	}

	@Override
	public void start() {
		delegate.start();
	}

	@Override
	public CompletableFuture<Void> checkForUpdates(boolean manual) {
		return retry("checkForUpdates", () -> delegate.checkForUpdates(manual));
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
		return retry("update", () -> delegate.update(pluginId, progress));
	}

	@Override
	public CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress) {
		return retry("install", () -> delegate.install(pluginId, progress));
	}

	@Override
	public CompletableFuture<Void> rollback(String pluginId, String targetVersion) {
		return retry("rollback", () -> delegate.rollback(pluginId, targetVersion));
	}

	@Override
	public List<String> rollbackVersions(String pluginId) {
		return delegate.rollbackVersions(pluginId);
	}

	@Override
	public void close() {
		delegate.close();
	}
}
