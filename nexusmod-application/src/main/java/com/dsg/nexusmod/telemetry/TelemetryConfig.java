package com.dsg.nexusmod.telemetry;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.dsg.nexusmod.ui.SettingsService;

/**
 * Configuração efetiva do subsistema de telemetria, carregada do namespace
 * {@code system} do {@link SettingsService} com valores padrão seguros e
 * validação de entradas inválidas.
 *
 * @param enabled                liga/desliga o hub como um todo
 * @param metricsIntervalSeconds intervalo do snapshot; zero desliga a coleta periódica
 * @param metricsSources         coletores habilitados
 * @param auditCategories        allowlist de categorias; vazio = todas
 * @param exportersEnabled       allowlist de pluginIds; vazio = todos
 * @param queueMaxRecords        fila máxima por assinante
 * @param messageMaxLength       limite de mensagem de auditoria
 * @param metadataMaxBytes       limite do JSON de metadados
 * @param pluginEventsPerSecond  quota de auditoria por plugin produtor
 * @param closeTimeoutMillis     prazo de drenagem no unload/shutdown
 */
public record TelemetryConfig(
		boolean enabled,
		int metricsIntervalSeconds,
		Set<String> metricsSources,
		Set<String> auditCategories,
		Set<String> exportersEnabled,
		int queueMaxRecords,
		int messageMaxLength,
		int metadataMaxBytes,
		int pluginEventsPerSecond,
		long closeTimeoutMillis) {

	/** Namespace das chaves de configuração do sistema. */
	public static final String SYSTEM_NAMESPACE = "system";
	/** Chave que liga/desliga o hub. */
	public static final String KEY_ENABLED = "telemetry.enabled";
	/** Chave do intervalo de coleta. */
	public static final String KEY_METRICS_INTERVAL = "telemetry.metrics.intervalSeconds";
	/** Chave das fontes de métricas. */
	public static final String KEY_METRICS_SOURCES = "telemetry.metrics.sources";
	/** Chave da allowlist de categorias. */
	public static final String KEY_AUDIT_CATEGORIES = "telemetry.audit.categories";
	/** Chave da allowlist de exportadores. */
	public static final String KEY_EXPORTERS_ENABLED = "telemetry.exporters.enabled";
	/** Chave do tamanho máximo da fila por assinante. */
	public static final String KEY_QUEUE_MAX_RECORDS = "telemetry.queue.maxRecords";
	/** Chave do tamanho máximo de mensagem. */
	public static final String KEY_MESSAGE_MAX_LENGTH = "telemetry.message.maxLength";
	/** Chave do limite de metadados. */
	public static final String KEY_METADATA_MAX_BYTES = "telemetry.metadata.maxBytes";
	/** Chave da quota de eventos por plugin. */
	public static final String KEY_EVENTS_PER_SECOND = "telemetry.plugin.eventsPerSecond";
	/** Chave do timeout de encerramento. */
	public static final String KEY_CLOSE_TIMEOUT_MILLIS = "telemetry.closeTimeoutMillis";

	/** Fontes de métricas padrão. */
	public static final Set<String> DEFAULT_SOURCES = Set.of("jvm", "process", "plugins", "operations");

	private static final System.Logger log = System.getLogger(TelemetryConfig.class.getName());

	/**
	 * Valida e aplica padrões para valores fora de faixa.
	 */
	public TelemetryConfig {
		metricsIntervalSeconds = metricsIntervalSeconds < 0 ? 30 : metricsIntervalSeconds;
		metricsSources = normalizeSources(metricsSources);
		auditCategories = normalizeValues(auditCategories, false);
		exportersEnabled = normalizeValues(exportersEnabled, false);
		queueMaxRecords = queueMaxRecords <= 0 ? 2000 : Math.min(queueMaxRecords, 100_000);
		messageMaxLength = messageMaxLength <= 0 ? AuditRecord.MAX_MESSAGE_LENGTH
				: Math.min(messageMaxLength, AuditRecord.MAX_MESSAGE_LENGTH);
		metadataMaxBytes = metadataMaxBytes <= 0 ? AuditRecord.MAX_METADATA_BYTES
				: Math.min(metadataMaxBytes, AuditRecord.MAX_METADATA_BYTES);
		pluginEventsPerSecond = pluginEventsPerSecond <= 0 ? 20 : pluginEventsPerSecond;
		closeTimeoutMillis = closeTimeoutMillis <= 0 ? 2000 : closeTimeoutMillis;
	}

	/**
	 * Configuração padrão do subsistema.
	 *
	 * @return configuração com todos os padrões documentados
	 */
	public static TelemetryConfig defaults() {
		return new TelemetryConfig(true, 30, DEFAULT_SOURCES, Set.of(), Set.of(), 2000,
				AuditRecord.MAX_MESSAGE_LENGTH, AuditRecord.MAX_METADATA_BYTES, 20, 2000);
	}

	/**
	 * Carrega a configuração do namespace {@code system}, caindo nos padrões com
	 * aviso em log quando um valor estiver ausente ou inválido.
	 *
	 * @param settings serviço de configurações; pode ser {@code null}
	 * @return configuração efetiva
	 */
	public static TelemetryConfig load(SettingsService settings) {
		if (settings == null) {
			return defaults();
		}
		TelemetryConfig defaults = defaults();
		boolean enabled = parseBoolean(settings, KEY_ENABLED, defaults.enabled());
		int interval = parseNonNegativeInt(settings, KEY_METRICS_INTERVAL, defaults.metricsIntervalSeconds());
		Set<String> sources = parseList(settings, KEY_METRICS_SOURCES, defaults.metricsSources());
		Set<String> categories = parseList(settings, KEY_AUDIT_CATEGORIES, defaults.auditCategories());
		Set<String> exporters = parseList(settings, KEY_EXPORTERS_ENABLED, defaults.exportersEnabled());
		int queue = parsePositiveInt(settings, KEY_QUEUE_MAX_RECORDS, defaults.queueMaxRecords());
		int messageLength = parsePositiveInt(settings, KEY_MESSAGE_MAX_LENGTH, defaults.messageMaxLength());
		int metadataBytes = parsePositiveInt(settings, KEY_METADATA_MAX_BYTES, defaults.metadataMaxBytes());
		int eventsPerSecond = parsePositiveInt(settings, KEY_EVENTS_PER_SECOND, defaults.pluginEventsPerSecond());
		long closeTimeout = parsePositiveLong(settings, KEY_CLOSE_TIMEOUT_MILLIS, defaults.closeTimeoutMillis());
		return new TelemetryConfig(enabled, interval, sources, categories, exporters, queue, messageLength,
				metadataBytes, eventsPerSecond, closeTimeout);
	}

	private static boolean parseBoolean(SettingsService settings, String key, boolean defaultValue) {
		String value = settings.get(SYSTEM_NAMESPACE, key, null);
		if (value == null || value.isBlank()) {
			return defaultValue;
		}
		String normalized = value.trim().toLowerCase(Locale.ROOT);
		if ("true".equals(normalized)) {
			return true;
		}
		if ("false".equals(normalized)) {
			return false;
		}
		log.log(System.Logger.Level.WARNING, "Valor inválido para " + SYSTEM_NAMESPACE + "/" + key + ": '"
				+ value + "'; usando padrão " + defaultValue);
		return defaultValue;
	}

	private static int parseNonNegativeInt(SettingsService settings, String key, int defaultValue) {
		String value = settings.get(SYSTEM_NAMESPACE, key, null);
		if (value == null || value.isBlank()) {
			return defaultValue;
		}
		try {
			int parsed = Integer.parseInt(value.trim());
			if (parsed >= 0) {
				return parsed;
			}
		} catch (NumberFormatException ignored) {
			// cai no aviso abaixo
		}
		log.log(System.Logger.Level.WARNING, "Valor inválido para " + SYSTEM_NAMESPACE + "/" + key + ": '"
				+ value + "'; usando padrão " + defaultValue);
		return defaultValue;
	}

	private static int parsePositiveInt(SettingsService settings, String key, int defaultValue) {
		int parsed = parseNonNegativeInt(settings, key, defaultValue);
		return parsed > 0 ? parsed : defaultValue;
	}

	private static long parsePositiveLong(SettingsService settings, String key, long defaultValue) {
		String value = settings.get(SYSTEM_NAMESPACE, key, null);
		if (value == null || value.isBlank()) {
			return defaultValue;
		}
		try {
			long parsed = Long.parseLong(value.trim());
			if (parsed > 0) {
				return parsed;
			}
		} catch (NumberFormatException ignored) {
			// cai no aviso abaixo
		}
		log.log(System.Logger.Level.WARNING, "Valor inválido para " + SYSTEM_NAMESPACE + "/" + key + ": '"
				+ value + "'; usando padrão " + defaultValue);
		return defaultValue;
	}

	private static Set<String> parseList(SettingsService settings, String key, Set<String> defaultValue) {
		String value = settings.get(SYSTEM_NAMESPACE, key, null);
		if (value == null) {
			return defaultValue;
		}
		Set<String> parsed = new LinkedHashSet<>();
		for (String part : value.split(",")) {
			String trimmed = part.trim();
			if (!trimmed.isEmpty()) {
				parsed.add(trimmed);
			}
		}
		if (KEY_METRICS_SOURCES.equals(key)) {
			return normalizeSources(parsed);
		}
		return Collections.unmodifiableSet(parsed);
	}

	private static Set<String> normalizeSources(Set<String> sources) {
		if (sources == null) {
			return DEFAULT_SOURCES;
		}
		Set<String> result = new LinkedHashSet<>();
		for (String source : sources) {
			if (source != null && !source.isBlank()) {
				result.add(source.trim().toLowerCase(Locale.ROOT));
			}
		}
		return Collections.unmodifiableSet(result);
	}

	private static Set<String> normalizeValues(Set<String> values, boolean lowerCase) {
		if (values == null || values.isEmpty()) {
			return Set.of();
		}
		Set<String> result = new LinkedHashSet<>();
		for (String value : values) {
			if (value != null && !value.isBlank()) {
				String trimmed = value.trim();
				result.add(lowerCase ? trimmed.toLowerCase(Locale.ROOT) : trimmed);
			}
		}
		return Collections.unmodifiableSet(result);
	}

	/**
	 * Informa se um coletor de métricas está habilitado.
	 *
	 * @param source nome da fonte
	 * @return {@code true} se presente em {@link #metricsSources()}
	 */
	public boolean hasSource(String source) {
		return source != null && metricsSources.contains(source.toLowerCase(Locale.ROOT));
	}

	/**
	 * Informa se um exportador está autorizado pela allowlist.
	 *
	 * @param pluginId identificador do plugin exportador
	 * @return {@code true} se a allowlist estiver vazia ou contiver o plugin
	 */
	public boolean isExporterAllowed(String pluginId) {
		return exportersEnabled.isEmpty() || (pluginId != null && exportersEnabled.contains(pluginId));
	}
}
