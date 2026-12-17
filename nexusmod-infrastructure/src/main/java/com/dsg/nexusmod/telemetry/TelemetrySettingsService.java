package com.dsg.nexusmod.telemetry;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * Decorator de {@link SettingsService} que audita alterações de configuração.
 *
 * <p>Chaves do namespace {@code system} com prefixo {@code telemetry.} não geram
 * auditoria (evitando laço com o próprio hub) e disparam o callback opcional de
 * recarga de configuração. O valor persistido nunca é incluído nos metadados.</p>
 */
public class TelemetrySettingsService implements SettingsService {

	private final SettingsService delegate;
	private final TelemetryPort telemetry;
	private final Clock clock;
	private final Runnable onTelemetryConfigChanged;

	/**
	 * Cria o decorator.
	 *
	 * @param delegate                  serviço real; não pode ser nulo
	 * @param telemetry                 porta de emissão; {@code null} usa porta no-op
	 * @param clock                     relógio; {@code null} usa relógio do sistema
	 * @param onTelemetryConfigChanged  callback opcional executado após alteração de
	 *                                  chave {@code telemetry.*}
	 */
	public TelemetrySettingsService(SettingsService delegate, TelemetryPort telemetry, Clock clock,
			Runnable onTelemetryConfigChanged) {
		this.delegate = Objects.requireNonNull(delegate, "delegate");
		this.telemetry = telemetry == null ? TelemetryPort.noop() : telemetry;
		this.clock = clock == null ? Clock.systemUTC() : clock;
		this.onTelemetryConfigChanged = onTelemetryConfigChanged;
	}

	@Override
	public String get(String pluginId, String key, String defaultValue) {
		return delegate.get(pluginId, key, defaultValue);
	}

	@Override
	public void set(String pluginId, String key, String value) {
		delegate.set(pluginId, key, value);
		if (isTelemetryKey(pluginId, key)) {
			if (onTelemetryConfigChanged != null) {
				try {
					onTelemetryConfigChanged.run();
				} catch (RuntimeException ignored) {
					// A recarga de configuração não deve falhar a gravação.
				}
			}
			return;
		}
		Map<String, Object> metadata = new LinkedHashMap<>();
		metadata.put("namespace", pluginId);
		metadata.put("key", key);
		String targetId = (pluginId == null ? "" : pluginId) + "/" + (key == null ? "" : key);
		AuditEvents.emit(telemetry, AuditEvents.record(clock, AuditEvents.CATEGORY_SETTINGS, "SET", "setting",
				targetId, Outcome.SUCCESS, Severity.INFO, AuditEvents.newCorrelationId(),
				"Configuração alterada", metadata));
	}

	@Override
	public Map<String, String> getAll(String pluginId) {
		return delegate.getAll(pluginId);
	}

	@Override
	public void register(SettingsContributor contributor) {
		delegate.register(contributor);
	}

	@Override
	public void unregister(SettingsContributor contributor) {
		delegate.unregister(contributor);
	}

	@Override
	public List<SettingsContributor> getContributors() {
		return delegate.getContributors();
	}

	@Override
	public void addContributorsListener(Runnable listener) {
		delegate.addContributorsListener(listener);
	}

	@Override
	public void removeContributorsListener(Runnable listener) {
		delegate.removeContributorsListener(listener);
	}

	private static boolean isTelemetryKey(String pluginId, String key) {
		return TelemetryConfig.SYSTEM_NAMESPACE.equals(pluginId) && key != null && key.startsWith("telemetry.");
	}
}
