package com.dsg.nexusmod.telemetry;

import java.util.List;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsField;

/**
 * Seção mínima de configurações do host para telemetria, expondo apenas as
 * chaves básicas no namespace {@code system}.
 */
public final class TelemetrySettingsContributor implements SettingsContributor {

	/** Namespace das configurações do sistema. */
	public static final String ID = TelemetryConfig.SYSTEM_NAMESPACE;

	@Override
	public String id() {
		return ID;
	}

	@Override
	public String title() {
		return "Telemetria";
	}

	@Override
	public List<SettingsField> fields() {
		return List.of(
				SettingsField.bool(TelemetryConfig.KEY_ENABLED, "Ativar telemetria", true),
				SettingsField.text(TelemetryConfig.KEY_METRICS_INTERVAL,
						"Intervalo de coleta de métricas (segundos; 0 desliga)", "30"),
				SettingsField.text(TelemetryConfig.KEY_EXPORTERS_ENABLED,
						"Exportadores habilitados (pluginIds separados por vírgula; vazio = todos)", ""));
	}
}
