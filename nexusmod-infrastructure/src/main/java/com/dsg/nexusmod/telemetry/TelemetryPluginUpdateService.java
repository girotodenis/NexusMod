package com.dsg.nexusmod.telemetry;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import com.dsg.nexusmod.updates.DownloadProgress;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateStatus;

/**
 * Decorator de {@link PluginUpdateService} que emite auditoria para as
 * operações assíncronas de atualização, instalação pelo catálogo e rollback,
 * incluindo correlação, duração e resultado.
 */
public class TelemetryPluginUpdateService implements PluginUpdateService {

	private final PluginUpdateService delegate;
	private final TelemetryPort telemetry;
	private final Clock clock;

	/**
	 * Cria o decorator com relógio do sistema.
	 *
	 * @param delegate  serviço real; não pode ser nulo
	 * @param telemetry porta de emissão; {@code null} usa porta no-op
	 */
	public TelemetryPluginUpdateService(PluginUpdateService delegate, TelemetryPort telemetry) {
		this(delegate, telemetry, Clock.systemUTC());
	}

	/**
	 * Cria o decorator com relógio injetável.
	 *
	 * @param delegate  serviço real; não pode ser nulo
	 * @param telemetry porta de emissão; {@code null} usa porta no-op
	 * @param clock     relógio; {@code null} usa relógio do sistema
	 */
	public TelemetryPluginUpdateService(PluginUpdateService delegate, TelemetryPort telemetry, Clock clock) {
		this.delegate = Objects.requireNonNull(delegate, "delegate");
		this.telemetry = telemetry == null ? TelemetryPort.noop() : telemetry;
		this.clock = clock == null ? Clock.systemUTC() : clock;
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
		delegate.setCatalogUrl(url);
	}

	@Override
	public void start() {
		delegate.start();
	}

	@Override
	public CompletableFuture<Void> checkForUpdates(boolean manual) {
		return delegate.checkForUpdates(manual);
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
		return trackOperation("UPDATE", pluginId, () -> delegate.update(pluginId, progress), Map.of());
	}

	@Override
	public CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress) {
		return trackOperation("INSTALL", pluginId, () -> delegate.install(pluginId, progress), Map.of());
	}

	@Override
	public CompletableFuture<Void> rollback(String pluginId, String targetVersion) {
		Map<String, Object> extra = new LinkedHashMap<>();
		extra.put("targetVersion", targetVersion);
		return trackOperation("ROLLBACK", pluginId, () -> delegate.rollback(pluginId, targetVersion), extra);
	}

	@Override
	public List<String> rollbackVersions(String pluginId) {
		return delegate.rollbackVersions(pluginId);
	}

	@Override
	public void close() {
		delegate.close();
	}

	private CompletableFuture<Void> trackOperation(String action, String pluginId,
			java.util.function.Supplier<CompletableFuture<Void>> operation, Map<String, Object> extraMetadata) {
		long start = System.nanoTime();
		String correlation = AuditEvents.newCorrelationId();
		try {
			CompletableFuture<Void> future = operation.get();
			if (future == null) {
				return null;
			}
			return future.whenComplete((ignored, error) -> {
				long duration = (System.nanoTime() - start) / 1_000_000L;
				Map<String, Object> metadata = new LinkedHashMap<>(extraMetadata);
				metadata.put("pluginId", pluginId);
				metadata.put("durationMs", duration);
				if (error != null) {
					metadata.put("error", error.getClass().getSimpleName());
					AuditEvents.emit(telemetry, AuditEvents.record(clock, AuditEvents.CATEGORY_UPDATE, action,
							"plugin", pluginId, Outcome.FAILURE, Severity.ERROR, correlation,
							"Falha na operação de atualização de plugin", metadata));
				} else {
					AuditEvents.emit(telemetry, AuditEvents.record(clock, AuditEvents.CATEGORY_UPDATE, action,
							"plugin", pluginId, Outcome.SUCCESS, Severity.INFO, correlation,
							"Operação de atualização de plugin concluída", metadata));
				}
			});
		} catch (RuntimeException e) {
			Map<String, Object> metadata = new LinkedHashMap<>(extraMetadata);
			metadata.put("pluginId", pluginId);
			metadata.put("durationMs", (System.nanoTime() - start) / 1_000_000L);
			metadata.put("error", e.getClass().getSimpleName());
			AuditEvents.emit(telemetry, AuditEvents.record(clock, AuditEvents.CATEGORY_UPDATE, action,
					"plugin", pluginId, Outcome.FAILURE, Severity.ERROR, correlation,
					"Falha na operação de atualização de plugin", metadata));
			throw e;
		}
	}
}
