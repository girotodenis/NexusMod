package com.dsg.nexusmod.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.pf4j.ExtensionPoint;

import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.osgi.AppSettingsRepository;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginScope;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.osgi.PluginSettingsRepository;
import com.dsg.nexusmod.osgi.UnitOfWork;
import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.nexusmod.osgi.HostEnvironment;

/**
 * Testes de contrato dos tipos de telemetria expostos em nexusmod-api.
 */
class TelemetryContractsTest {

	@Test
	void auditRecordNormalizaTruncaEValida() {
		StringBuilder longMessage = new StringBuilder();
		for (int i = 0; i < AuditRecord.MAX_MESSAGE_LENGTH + 100; i++) {
			longMessage.append('x');
		}
		AuditRecord record = new AuditRecord(10, null, "plugin", "demo", "PLUGIN", "INSTALL", null, null,
				null, null, null, null, longMessage.toString(), null, 0);
		assertEquals("", record.sessionId());
		assertEquals("", record.targetType());
		assertEquals("", record.targetId());
		assertEquals(Outcome.SUCCESS, record.outcome());
		assertEquals(Severity.INFO, record.severity());
		assertEquals("", record.correlationId());
		assertEquals("", record.appVersion());
		assertEquals(AuditRecord.CURRENT_SCHEMA_VERSION, record.schemaVersion());
		assertEquals(JsonObject.empty(), record.metadata());
		assertEquals(AuditRecord.MAX_MESSAGE_LENGTH, record.message().length());

		assertThrows(NullPointerException.class,
				() -> new AuditRecord(10, "", null, "demo", "PLUGIN", "INSTALL", "", "", Outcome.SUCCESS,
						Severity.INFO, "", "", "", null, 1));
		assertThrows(IllegalArgumentException.class,
				() -> new AuditRecord(10, "", "plugin", "demo", " ", "INSTALL", "", "", Outcome.SUCCESS,
						Severity.INFO, "", "", "", null, 1));
		assertThrows(IllegalArgumentException.class,
				() -> new AuditRecord(-1, "", "plugin", "demo", "PLUGIN", "INSTALL", "", "", Outcome.SUCCESS,
						Severity.INFO, "", "", "", null, 1));
	}

	@Test
	void auditRecordRejeitaMetadataAcimaDoLimite() {
		StringBuilder huge = new StringBuilder();
		for (int i = 0; i < AuditRecord.MAX_METADATA_BYTES + 100; i++) {
			huge.append('a');
		}
		JsonObject metadata = JsonObject.builder().put("blob", huge.toString()).build();
		assertThrows(IllegalArgumentException.class,
				() -> new AuditRecord(10, "", "plugin", "demo", "PLUGIN", "INSTALL", "", "", Outcome.SUCCESS,
						Severity.INFO, "", "", "", metadata, 1));
	}

	@Test
	void subscriptionNormalizaEFiltra() {
		TelemetrySubscription defaults = TelemetrySubscription.defaults();
		assertTrue(defaults.acceptsKind(TelemetryKind.AUDIT));
		assertTrue(defaults.acceptsKind(TelemetryKind.METRICS));
		assertEquals(TelemetrySubscription.DEFAULT_MAX_BATCH_SIZE, defaults.maxBatchSize());

		TelemetrySubscription normalized = new TelemetrySubscription(null, null, "  ", null, -5, -10);
		assertTrue(normalized.acceptsKind(TelemetryKind.METRICS));
		assertEquals(null, normalized.pluginFilter());
		assertEquals(Severity.INFO, normalized.minSeverity());
		assertEquals(TelemetrySubscription.DEFAULT_MAX_BATCH_SIZE, normalized.maxBatchSize());
		assertEquals(0, normalized.maxBatchDelayMillis());

		TelemetrySubscription filtered = new TelemetrySubscription(Set.of(TelemetryKind.AUDIT),
				Set.of("PLUGIN"), "demo", Severity.WARN, 10, 5);
		AuditRecord info = new AuditRecord(1, "", "plugin", "demo", "PLUGIN", "X", "", "", Outcome.SUCCESS,
				Severity.INFO, "", "", "", null, 1);
		AuditRecord warnOtherCategory = new AuditRecord(1, "", "plugin", "demo", "OTHER", "X", "", "",
				Outcome.SUCCESS, Severity.WARN, "", "", "", null, 1);
		AuditRecord warn = new AuditRecord(1, "", "plugin", "demo", "PLUGIN", "X", "", "", Outcome.SUCCESS,
				Severity.WARN, "", "", "", null, 1);
		assertFalse(filtered.acceptsAudit(info));
		assertFalse(filtered.acceptsAudit(warnOtherCategory));
		assertTrue(filtered.acceptsAudit(warn));
		assertFalse(filtered.acceptsMetrics(MetricsSnapshot.empty(1, 1)));
	}

	@Test
	void snapshotNormalizaColecoesEImutabilidade() {
		MetricsSnapshot snapshot = new MetricsSnapshot(10, 2, null, null, null,
				Map.of("a", -1.0), Map.of("t", new TimerStats(2, 10, 6)), Map.of("g", Double.NaN));
		assertEquals(JvmMetrics.empty(), snapshot.jvm());
		assertEquals(ProcessMetrics.empty(), snapshot.process());
		assertTrue(snapshot.plugins().isEmpty());
		assertEquals(0.0, snapshot.counters().get("a"));
		assertEquals(5.0, snapshot.timers().get("t").meanMillis());
		assertEquals(0.0, snapshot.gauges().get("g"));
		assertThrows(UnsupportedOperationException.class, () -> snapshot.counters().put("x", 1.0));
		assertThrows(IllegalArgumentException.class, () -> MetricsSnapshot.empty(-1, 0));
		assertThrows(IllegalArgumentException.class, () -> new PluginMetrics(" ", "", "", false, 0));

		JvmMetrics jvm = new JvmMetrics(-5, -1, 0, 0, -1, -1, 0, 0, 0, 0, 0);
		assertEquals(0, jvm.heapUsedBytes());
		assertEquals(0, jvm.threadsActive());
	}

	@Test
	void telemetryPortNoopNaoLancaNemRetornaNulo() {
		TelemetryPort port = TelemetryPort.noop();
		port.audit(AuditRecord.of(1, "plugin", "demo", "C", "A", Outcome.SUCCESS, Severity.INFO, "m"));
		assertNotNull(port.counter("x", Map.of("plugin", "demo")));
		Gauge gauge = port.gauge("g", () -> new BigDecimal("1"), Map.of());
		assertNotNull(gauge);
		gauge.close();
		Timer timer = port.timer("t", Map.of());
		assertNotNull(timer);
		timer.record(java.time.Duration.ofMillis(5));
		assertNotNull(Counter.noop());
		assertNotNull(Timer.noop());
		assertNotNull(Gauge.noop());
	}

	@Test
	void pluginServicesPadraoDevolveTelemetriaNoop() throws Exception {
		assertTrue(PluginServices.class.getMethod("telemetry").isDefault());
		assertTrue(ExtensionPoint.class.isAssignableFrom(TelemetryExporterProvider.class));

		PluginServices services = new MinimalPluginServices();
		assertNotNull(services.telemetry());
		assertEquals(TelemetryPort.noop(), services.telemetry());
	}

	/**
	 * Implementação mínima de {@link PluginServices} para verificar o método
	 * padrão de telemetria.
	 */
	private static final class MinimalPluginServices implements PluginServices {
		@Override
		public PluginSettingsRepository pluginSettings() {
			return null;
		}

		@Override
		public AppSettingsRepository appSettings() {
			return null;
		}

		@Override
		public UnitOfWork unitOfWork() {
			return null;
		}

		@Override
		public SettingsService settings() {
			return null;
		}

		@Override
		public PluginInstallService install() {
			return null;
		}

		@Override
		public HostEnvironment environment() {
			return null;
		}

		@Override
		public EventBus events() {
			return null;
		}

		@Override
		public PluginUpdateService updates() {
			return null;
		}

		@Override
		public PluginScope scope() {
			return null;
		}
	}
}
