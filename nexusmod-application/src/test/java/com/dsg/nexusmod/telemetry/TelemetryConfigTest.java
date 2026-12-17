package com.dsg.nexusmod.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * Testes de carregamento e validação de {@link TelemetryConfig}.
 */
class TelemetryConfigTest {

	@Test
	void defaultsSaoSeguros() {
		TelemetryConfig config = TelemetryConfig.defaults();
		assertTrue(config.enabled());
		assertEquals(30, config.metricsIntervalSeconds());
		assertTrue(config.hasSource("jvm"));
		assertTrue(config.hasSource("process"));
		assertTrue(config.hasSource("plugins"));
		assertTrue(config.hasSource("operations"));
		assertTrue(config.auditCategories().isEmpty());
		assertTrue(config.exportersEnabled().isEmpty());
		assertEquals(2000, config.queueMaxRecords());
		assertEquals(1024, config.messageMaxLength());
		assertEquals(4096, config.metadataMaxBytes());
		assertEquals(20, config.pluginEventsPerSecond());
		assertEquals(2000, config.closeTimeoutMillis());
		assertTrue(config.isExporterAllowed("qualquer"));
	}

	@Test
	void valoresInvalidosCaemNoPadraoSemExcecao() {
		TelemetryConfig config = new TelemetryConfig(true, -5, null, null, null, 0, 99999, 99999, -1, -10);
		assertEquals(30, config.metricsIntervalSeconds());
		assertEquals(2000, config.queueMaxRecords());
		assertEquals(AuditRecord.MAX_MESSAGE_LENGTH, config.messageMaxLength());
		assertEquals(AuditRecord.MAX_METADATA_BYTES, config.metadataMaxBytes());
		assertEquals(20, config.pluginEventsPerSecond());
		assertEquals(2000, config.closeTimeoutMillis());
		assertTrue(config.hasSource("jvm"));
	}

	@Test
	void loadLeChavesDoNamespaceSystemEPreservaPadraoEmErro() {
		InMemorySettings settings = new InMemorySettings();
		settings.set("system", TelemetryConfig.KEY_ENABLED, "false");
		settings.set("system", TelemetryConfig.KEY_METRICS_INTERVAL, "0");
		settings.set("system", TelemetryConfig.KEY_METRICS_SOURCES, "jvm, operations");
		settings.set("system", TelemetryConfig.KEY_AUDIT_CATEGORIES, "PLUGIN, SETTINGS");
		settings.set("system", TelemetryConfig.KEY_EXPORTERS_ENABLED, "apm, audit");
		settings.set("system", TelemetryConfig.KEY_QUEUE_MAX_RECORDS, "50");
		settings.set("system", TelemetryConfig.KEY_MESSAGE_MAX_LENGTH, "100");
		settings.set("system", TelemetryConfig.KEY_METADATA_MAX_BYTES, "200");
		settings.set("system", TelemetryConfig.KEY_EVENTS_PER_SECOND, "5");
		settings.set("system", TelemetryConfig.KEY_CLOSE_TIMEOUT_MILLIS, "500");

		TelemetryConfig config = TelemetryConfig.load(settings);
		assertFalse(config.enabled());
		assertEquals(0, config.metricsIntervalSeconds());
		assertEquals(Set.of("jvm", "operations"), config.metricsSources());
		assertFalse(config.hasSource("process"));
		assertEquals(Set.of("PLUGIN", "SETTINGS"), config.auditCategories());
		assertEquals(Set.of("apm", "audit"), config.exportersEnabled());
		assertEquals(50, config.queueMaxRecords());
		assertEquals(100, config.messageMaxLength());
		assertEquals(200, config.metadataMaxBytes());
		assertEquals(5, config.pluginEventsPerSecond());
		assertEquals(500, config.closeTimeoutMillis());
		assertTrue(config.isExporterAllowed("apm"));
		assertFalse(config.isExporterAllowed("outro"));

		settings.set("system", TelemetryConfig.KEY_ENABLED, "talvez");
		settings.set("system", TelemetryConfig.KEY_METRICS_INTERVAL, "abc");
		TelemetryConfig fallback = TelemetryConfig.load(settings);
		assertTrue(fallback.enabled());
		assertEquals(30, fallback.metricsIntervalSeconds());
		TelemetryConfig fromNull = TelemetryConfig.load(null);
		assertEquals(TelemetryConfig.defaults(), fromNull);
	}

	private static final class InMemorySettings implements SettingsService {
		private final Map<String, Map<String, String>> values = new HashMap<>();

		@Override
		public String get(String pluginId, String key, String defaultValue) {
			return values.getOrDefault(pluginId, Map.of()).getOrDefault(key, defaultValue);
		}

		@Override
		public void set(String pluginId, String key, String value) {
			values.computeIfAbsent(pluginId, k -> new HashMap<>()).put(key, value);
		}

		@Override
		public Map<String, String> getAll(String pluginId) {
			return Map.copyOf(values.getOrDefault(pluginId, Map.of()));
		}

		@Override
		public void register(SettingsContributor contributor) {
		}

		@Override
		public List<SettingsContributor> getContributors() {
			return List.of();
		}
	}
}
