package com.dsg.nexusmod.updates;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Implementação neutra usada quando o host ainda não montou o serviço de
 * atualização, mantendo os getters de {@code PluginServices} não-nulos.
 */
public final class DisabledPluginUpdateService implements PluginUpdateService {

	@Override
	public String defaultCatalogUrl() {
		return "";
	}

	@Override
	public String getCatalogUrl() {
		return "";
	}

	@Override
	public void setCatalogUrl(String url) {
	}

	@Override
	public void start() {
	}

	@Override
	public CompletableFuture<Void> checkForUpdates(boolean manual) {
		return CompletableFuture.completedFuture(null);
	}

	@Override
	public PluginUpdateStatus statusOf(String pluginId) {
		return null;
	}

	@Override
	public Map<String, PluginUpdateStatus> statuses() {
		return Map.of();
	}

	@Override
	public void addListener(Consumer<PluginUpdateStatus> listener) {
	}

	@Override
	public void removeListener(Consumer<PluginUpdateStatus> listener) {
	}

	@Override
	public CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress) {
		return failed();
	}

	@Override
	public CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress) {
		return failed();
	}

	@Override
	public CompletableFuture<Void> rollback(String pluginId, String targetVersion) {
		return failed();
	}

	@Override
	public List<String> rollbackVersions(String pluginId) {
		return List.of();
	}

	@Override
	public void close() {
	}

	private static CompletableFuture<Void> failed() {
		return CompletableFuture.failedFuture(new PluginUpdateException(
				PluginUpdateErrorCode.UPDATE_NOT_AVAILABLE, "Serviço de atualização indisponível"));
	}
}
