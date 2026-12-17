package com.dsg.nexusmod.telemetry;

import java.nio.file.Path;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import com.dsg.nexusmod.osgi.PluginInspection;
import com.dsg.nexusmod.osgi.PluginInstallOptions;
import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginUninstallResult;

/**
 * Decorator de {@link PluginInstallService} que emite registros de auditoria
 * para inspeção, instalação e desinstalação de plugins.
 *
 * <p>É uma camada transparente: não altera resultado nem exceções da operação
 * original e tolera falhas da emissão de telemetria. Deve ser o decorator mais
 * externo da cadeia para não duplicar eventos em retentativas.</p>
 */
public class TelemetryPluginInstallService implements PluginInstallService {

	private final PluginInstallService delegate;
	private final TelemetryPort telemetry;
	private final Clock clock;

	/**
	 * Cria o decorator com relógio do sistema.
	 *
	 * @param delegate  serviço real; não pode ser nulo
	 * @param telemetry porta de emissão; {@code null} usa porta no-op
	 */
	public TelemetryPluginInstallService(PluginInstallService delegate, TelemetryPort telemetry) {
		this(delegate, telemetry, Clock.systemUTC());
	}

	/**
	 * Cria o decorator com relógio injetável.
	 *
	 * @param delegate  serviço real; não pode ser nulo
	 * @param telemetry porta de emissão; {@code null} usa porta no-op
	 * @param clock     relógio; {@code null} usa relógio do sistema
	 */
	public TelemetryPluginInstallService(PluginInstallService delegate, TelemetryPort telemetry, Clock clock) {
		this.delegate = Objects.requireNonNull(delegate, "delegate");
		this.telemetry = telemetry == null ? TelemetryPort.noop() : telemetry;
		this.clock = clock == null ? Clock.systemUTC() : clock;
	}

	@Override
	public PluginInspection inspect(Path jarPath) {
		long start = System.nanoTime();
		String correlation = AuditEvents.newCorrelationId();
		try {
			PluginInspection result = delegate.inspect(jarPath);
			boolean valid = result != null && result.isValid();
			Map<String, Object> metadata = new LinkedHashMap<>();
			metadata.put("jar", fileName(jarPath));
			metadata.put("valid", valid);
			metadata.put("durationMs", elapsedMillis(start));
			if (result != null) {
				metadata.put("pluginId", result.pluginId());
				metadata.put("issues", result.issues().size());
			}
			AuditEvents.emit(telemetry, AuditEvents.record(clock, AuditEvents.CATEGORY_PLUGIN, "INSPECT",
					"plugin", result == null ? fileName(jarPath) : result.pluginId(),
					valid ? Outcome.SUCCESS : Outcome.FAILURE,
					valid ? Severity.INFO : Severity.WARN, correlation,
					valid ? "Inspeção de plugin concluída" : "Inspeção de plugin encontrou problemas", metadata));
			return result;
		} catch (RuntimeException e) {
			emitException("INSPECT", fileName(jarPath), correlation, start, e);
			throw e;
		}
	}

	@Override
	public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
		long start = System.nanoTime();
		String correlation = AuditEvents.newCorrelationId();
		try {
			PluginInstallResult result = delegate.install(jarPath, options);
			boolean success = result != null && result.success();
			Map<String, Object> metadata = new LinkedHashMap<>();
			metadata.put("jar", fileName(jarPath));
			metadata.put("durationMs", elapsedMillis(start));
			if (result != null) {
				metadata.put("pluginId", result.pluginId());
				metadata.put("version", result.version());
				metadata.put("state", result.state());
				metadata.put("errorCode", result.errorCode() == null ? null : result.errorCode().name());
				metadata.put("rollbackAttempted", result.rollbackAttempted());
				metadata.put("rollbackSucceeded", result.rollbackSucceeded());
			}
			AuditEvents.emit(telemetry, AuditEvents.record(clock, AuditEvents.CATEGORY_PLUGIN, "INSTALL",
					"plugin", result == null || result.pluginId() == null ? fileName(jarPath) : result.pluginId(),
					success ? Outcome.SUCCESS : Outcome.FAILURE,
					success ? Severity.INFO : Severity.WARN, correlation,
					success ? "Plugin instalado" : "Falha ao instalar plugin", metadata));
			return result;
		} catch (RuntimeException e) {
			emitException("INSTALL", fileName(jarPath), correlation, start, e);
			throw e;
		}
	}

	@Override
	public PluginUninstallResult uninstall(String pluginId) {
		long start = System.nanoTime();
		String correlation = AuditEvents.newCorrelationId();
		try {
			PluginUninstallResult result = delegate.uninstall(pluginId);
			boolean success = result != null && result.success();
			Map<String, Object> metadata = new LinkedHashMap<>();
			metadata.put("durationMs", elapsedMillis(start));
			if (result != null) {
				metadata.put("pluginId", result.pluginId());
				metadata.put("errorCode", result.errorCode() == null ? null : result.errorCode().name());
			}
			AuditEvents.emit(telemetry, AuditEvents.record(clock, AuditEvents.CATEGORY_PLUGIN, "UNINSTALL",
					"plugin", pluginId, success ? Outcome.SUCCESS : Outcome.FAILURE,
					success ? Severity.INFO : Severity.WARN, correlation,
					success ? "Plugin desinstalado" : "Falha ao desinstalar plugin", metadata));
			return result;
		} catch (RuntimeException e) {
			emitException("UNINSTALL", pluginId, correlation, start, e);
			throw e;
		}
	}

	private void emitException(String action, String targetId, String correlation, long start, Throwable error) {
		Map<String, Object> metadata = new LinkedHashMap<>();
		metadata.put("durationMs", elapsedMillis(start));
		metadata.put("error", error.getClass().getSimpleName());
		AuditEvents.emit(telemetry, AuditEvents.record(clock, AuditEvents.CATEGORY_PLUGIN, action, "plugin",
				targetId, Outcome.FAILURE, Severity.ERROR, correlation,
				"Falha inesperada na operação de plugin", metadata));
	}

	private static long elapsedMillis(long startNanos) {
		return (System.nanoTime() - startNanos) / 1_000_000L;
	}

	private static String fileName(Path path) {
		if (path == null) {
			return "";
		}
		Path fileName = path.getFileName();
		return fileName == null ? "" : fileName.toString();
	}
}
