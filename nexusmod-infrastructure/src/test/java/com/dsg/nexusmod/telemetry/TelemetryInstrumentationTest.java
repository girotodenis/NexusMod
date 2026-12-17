package com.dsg.nexusmod.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.application.PluginManagementUseCase;
import com.dsg.nexusmod.bootstrap.HostPluginServicesFactory;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInspection;
import com.dsg.nexusmod.osgi.PluginInstallOptions;
import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.osgi.PluginState;
import com.dsg.nexusmod.osgi.PluginUninstallResult;
import com.dsg.nexusmod.updates.DisabledPluginUpdateService;
import com.dsg.nexusmod.updates.DownloadProgress;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateStatus;

/**
 * Testes de instrumentação de telemetria na infraestrutura: decorators de
 * instalação/atualização/configurações, coletor de métricas, publicador
 * periódico, contribuição de configurações e porta por plugin.
 */
class TelemetryInstrumentationTest {

	private static final Clock CLOCK = Clock.fixed(Instant.ofEpochMilli(5_000), ZoneOffset.UTC);

	@Test
	void installDecoratorEmiteEventosDeSucessoFalhaEExcecao() {
		CapturingPort port = new CapturingPort();
		AtomicInteger installCalls = new AtomicInteger();
		PluginInstallService delegate = new StubInstallService() {
			@Override
			public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
				int call = installCalls.incrementAndGet();
				if (call == 1) {
					return PluginInstallResult.success("demo", "1.2.0", "STARTED", jarPath)
							.withRollback(false, false);
				}
				if (call == 2) {
					return PluginInstallResult.failure(jarPath, "demo", "1.2.0", "RESOLVED",
							com.dsg.nexusmod.osgi.PluginInstallErrorCode.INVALID_DESCRIPTOR, "ruim", null)
							.withRollback(true, false);
				}
				throw new IllegalStateException("explodiu");
			}

			@Override
			public PluginInspection inspect(Path jarPath) {
				return new PluginInspection(jarPath, "demo", "1.0.0", null, null, null, null, List.of(),
						List.of());
			}

			@Override
			public PluginUninstallResult uninstall(String pluginId) {
				return PluginUninstallResult.success(pluginId);
			}
		};
		TelemetryPluginInstallService service = new TelemetryPluginInstallService(delegate, port, CLOCK);

		PluginInspection inspection = service.inspect(Path.of("/tmp/demo.jar"));
		assertTrue(inspection.isValid());
		assertEquals(1, port.records.size());
		assertEquals("INSPECT", port.records.get(0).action());
		assertEquals(Outcome.SUCCESS, port.records.get(0).outcome());

		assertTrue(service.install(Path.of("/tmp/demo.jar")).success());
		AuditRecord success = port.records.get(1);
		assertEquals("INSTALL", success.action());
		assertEquals(Outcome.SUCCESS, success.outcome());
		assertEquals("demo", success.targetId());
		assertEquals("1.2.0", success.metadata().getString("version").orElse(""));
		assertTrue(success.metadata().getBoolean("rollbackAttempted").orElse(true) == false);
		assertTrue(success.metadata().getNumber("durationMs").isPresent());

		assertFalse(service.install(Path.of("/tmp/demo.jar")).success());
		AuditRecord failure = port.records.get(2);
		assertEquals(Outcome.FAILURE, failure.outcome());
		assertEquals(Severity.WARN, failure.severity());
		assertEquals("INVALID_DESCRIPTOR", failure.metadata().getString("errorCode").orElse(""));
		assertTrue(failure.metadata().getBoolean("rollbackAttempted").orElse(false));

		assertThrows(IllegalStateException.class, () -> service.install(Path.of("/tmp/demo.jar")));
		AuditRecord error = port.records.get(3);
		assertEquals(Outcome.FAILURE, error.outcome());
		assertEquals(Severity.ERROR, error.severity());
		assertEquals("IllegalStateException", error.metadata().getString("error").orElse(""));

		assertTrue(service.uninstall("demo").success());
		assertEquals("UNINSTALL", port.records.get(4).action());
		assertEquals(Outcome.SUCCESS, port.records.get(4).outcome());
		assertTrue(port.records.stream().allMatch(r -> !r.correlationId().isBlank()));
	}

	@Test
	void updateDecoratorAuditaUpdateInstallRollbackEExcecao() {
		CapturingPort port = new CapturingPort();
		PluginUpdateService delegate = new StubUpdateService() {
			@Override
			public CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress) {
				return CompletableFuture.completedFuture(null);
			}

			@Override
			public CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress) {
				return CompletableFuture.failedFuture(new IllegalStateException("falha"));
			}

			@Override
			public CompletableFuture<Void> rollback(String pluginId, String targetVersion) {
				return CompletableFuture.completedFuture(null);
			}
		};
		TelemetryPluginUpdateService service = new TelemetryPluginUpdateService(delegate, port, CLOCK);

		service.update("demo", null).join();
		AuditRecord update = port.records.get(0);
		assertEquals("UPDATE", update.action());
		assertEquals("UPDATE", update.category());
		assertEquals(Outcome.SUCCESS, update.outcome());
		assertEquals("demo", update.targetId());
		assertTrue(update.metadata().getNumber("durationMs").isPresent());

		service.install("demo", null).handle((v, e) -> null).join();
		AuditRecord install = port.records.get(1);
		assertEquals("INSTALL", install.action());
		assertEquals(Outcome.FAILURE, install.outcome());
		assertEquals(Severity.ERROR, install.severity());

		service.rollback("demo", "1.0.0").join();
		AuditRecord rollback = port.records.get(2);
		assertEquals("ROLLBACK", rollback.action());
		assertEquals("1.0.0", rollback.metadata().getString("targetVersion").orElse(""));

		PluginUpdateService throwing = new StubUpdateService() {
			@Override
			public CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress) {
				throw new IllegalStateException("síncrono");
			}
		};
		TelemetryPluginUpdateService throwingService = new TelemetryPluginUpdateService(throwing, port, CLOCK);
		assertThrows(IllegalStateException.class, () -> throwingService.update("x", null));
		assertEquals("UPDATE", port.records.get(3).action());
		assertEquals(Outcome.FAILURE, port.records.get(3).outcome());
	}

	@Test
	void settingsDecoratorAuditaSemValorEIgnoraNamespaceTelemetry() {
		CapturingPort port = new CapturingPort();
		InMemorySettings settings = new InMemorySettings();
		AtomicInteger reloads = new AtomicInteger();
		TelemetrySettingsService service = new TelemetrySettingsService(settings, port, CLOCK, reloads::incrementAndGet);

		service.set("pluginA", "theme", "segredo");
		assertEquals(1, port.records.size());
		AuditRecord record = port.records.get(0);
		assertEquals("SETTINGS", record.category());
		assertEquals("SET", record.action());
		assertEquals("pluginA/theme", record.targetId());
		assertEquals("pluginA", record.metadata().getString("namespace").orElse(""));
		assertEquals("theme", record.metadata().getString("key").orElse(""));
		assertFalse(record.metadata().toString().contains("segredo"));

		service.set("system", "telemetry.enabled", "false");
		assertEquals(1, port.records.size());
		assertEquals(1, reloads.get());
		assertEquals("false", service.get("system", "telemetry.enabled", "true"));
		assertTrue(service.getContributors().isEmpty());
	}

	@Test
	void collectorMontaSnapshotRespeitandoFontes(@TempDir Path tempDir) throws Exception {
		Files.createDirectories(tempDir.resolve("db"));
		Files.writeString(tempDir.resolve("db/app.db"), "12345");
		HostEnvironment env = HostEnvironment.forAppHome(tempDir);
		ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
		TelemetryHub hub = new TelemetryHub(TelemetryConfig.defaults(), CLOCK, executor);
		try {
			hub.producerPort("demo").counter("hits").add(2);
			hub.producerPort("demo").gauge("queue", () -> 3);
			hub.producerPort("demo").timer("op").record(Duration.ofMillis(4));
			HostTelemetryMetricsSource source = new HostTelemetryMetricsSource(hub,
					new FakePluginManagement(), env, CLOCK);

			MetricsSnapshot snapshot = source.collect(7, TelemetryConfig.defaults());
			assertEquals(5_000, snapshot.timestampEpochMs());
			assertEquals(7, snapshot.sequence());
			assertTrue(snapshot.jvm().uptimeMillis() >= 0);
			assertTrue(snapshot.jvm().threadsActive() >= 0);
			assertTrue(snapshot.process().availableProcessors() > 0);
			assertEquals(5, snapshot.process().appDbSizeBytes());
			assertEquals(1, snapshot.plugins().size());
			assertEquals("demo", snapshot.plugins().get(0).pluginId());
			assertTrue(snapshot.plugins().get(0).disabled());
			assertEquals(2.0, snapshot.counters().get("plugin.demo.hits"));
			assertEquals(3.0, snapshot.gauges().get("plugin.demo.queue"));
			assertEquals(1, snapshot.timers().get("plugin.demo.op").count());

			TelemetryConfig onlyJvm = new TelemetryConfig(true, 30, java.util.Set.of("jvm"), java.util.Set.of(),
					java.util.Set.of(), 100, 1024, 4096, 20, 300);
			MetricsSnapshot filtered = source.collect(8, onlyJvm);
			assertTrue(filtered.plugins().isEmpty());
			assertTrue(filtered.counters().isEmpty());
			assertEquals(0, filtered.process().availableProcessors());
		} finally {
			hub.close(Duration.ofMillis(200));
			executor.shutdownNow();
		}
	}

	@Test
	void publisherPeriodicoSoColetaComAssinanteECloseEhIdempotente() throws Exception {
		ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
		TelemetryConfig config = new TelemetryConfig(true, 0, TelemetryConfig.DEFAULT_SOURCES, java.util.Set.of(),
				java.util.Set.of(), 100, 1024, 4096, 20, 200);
		TelemetryHub hub = new TelemetryHub(config, CLOCK, executor);
		AtomicInteger collections = new AtomicInteger();
		TelemetryMetricsSource source = (sequence, cfg) -> {
			collections.incrementAndGet();
			return MetricsSnapshot.empty(CLOCK.millis(), sequence);
		};
		PeriodicMetricsPublisher publisher = new PeriodicMetricsPublisher(hub, source, hub::config);
		try {
			assertNull(publisher.publishNow());
			assertEquals(0, collections.get());
			publisher.start();

			List<MetricsSnapshot> received = new CopyOnWriteArrayList<>();
			hub.registerExporter("dash", new TelemetryExporter() {
				@Override
				public TelemetrySubscription subscription() {
					return new TelemetrySubscription(java.util.Set.of(TelemetryKind.METRICS),
							java.util.Set.of(), null, Severity.INFO, 1, 0);
				}

				@Override
				public void onMetrics(MetricsSnapshot snapshot) {
					received.add(snapshot);
				}
			});
			MetricsSnapshot published = publisher.publishNow();
			assertNotNull(published);
			assertEquals(1, collections.get());
			await(() -> received.size() == 1);
			assertEquals(1, received.get(0).sequence());
		} finally {
			publisher.close();
			publisher.close();
			hub.close(Duration.ofMillis(200));
			executor.shutdownNow();
		}
	}

	@Test
	void contributorDeConfiguracoesExpoeChavesBasicas() {
		TelemetrySettingsContributor contributor = new TelemetrySettingsContributor();
		assertEquals("system", contributor.id());
		assertEquals(3, contributor.fields().size());
		assertEquals("telemetry.enabled", contributor.fields().get(0).key());
		assertEquals("telemetry.metrics.intervalSeconds", contributor.fields().get(1).key());
		assertEquals("telemetry.exporters.enabled", contributor.fields().get(2).key());
	}

	@Test
	void factoryDeServicosEntregaPortaVinculadaAoPluginOuNoop() throws Exception {
		ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
		TelemetryHub hub = new TelemetryHub(TelemetryConfig.defaults(), CLOCK, executor);
		List<AuditRecord> received = new CopyOnWriteArrayList<>();
		try {
			HostPluginServicesFactory factory = new HostPluginServicesFactory();
			PluginServices withoutHub = factory.servicesFor(new Plugin("demo", "1.0", PluginState.STARTED, ""));
			assertEquals(TelemetryPort.noop(), withoutHub.telemetry());

			factory.setTelemetryHub(hub);
			hub.registerExporter("capture", new TelemetryExporter() {
				@Override
				public TelemetrySubscription subscription() {
					return new TelemetrySubscription(java.util.Set.of(TelemetryKind.AUDIT), java.util.Set.of(),
							null, Severity.INFO, 1, 0);
				}

				@Override
				public void onAudit(List<AuditRecord> batch) {
					received.addAll(batch);
				}
			});
			PluginServices services = factory.servicesFor(new Plugin("demo", "1.0", PluginState.STARTED, ""));
			services.telemetry().audit(AuditRecord.of(1_000, "qualquer", "outro", "C", "A", Outcome.SUCCESS,
					Severity.INFO, "mensagem"));
			await(() -> received.size() == 1);
			assertEquals("demo", received.get(0).actorId());
			assertEquals("plugin", received.get(0).actorType());
			assertEquals("demo", received.get(0).sessionId());
		} finally {
			hub.close(Duration.ofMillis(200));
			executor.shutdownNow();
		}
	}

	private static void await(BooleanSupplier condition) throws InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		while (System.nanoTime() < deadline) {
			if (condition.getAsBoolean()) {
				return;
			}
			Thread.sleep(5);
		}
		assertTrue(condition.getAsBoolean(), "condição não satisfeita dentro do tempo limite");
	}

	private static final class CapturingPort implements TelemetryPort {
		private final List<AuditRecord> records = new ArrayList<>();

		@Override
		public void audit(AuditRecord record) {
			records.add(record);
		}

		@Override
		public Counter counter(String name, Map<String, String> tags) {
			return Counter.noop();
		}

		@Override
		public Gauge gauge(String name, Supplier<Number> supplier, Map<String, String> tags) {
			return Gauge.noop();
		}

		@Override
		public Timer timer(String name, Map<String, String> tags) {
			return Timer.noop();
		}
	}

	private static class StubInstallService implements PluginInstallService {
		@Override
		public PluginInspection inspect(Path jarPath) {
			return PluginInspection.invalid(jarPath);
		}

		@Override
		public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
			return null;
		}

		@Override
		public PluginUninstallResult uninstall(String pluginId) {
			return null;
		}
	}

	private static class StubUpdateService implements PluginUpdateService {
		private final DisabledPluginUpdateService defaults = new DisabledPluginUpdateService();

		@Override
		public String defaultCatalogUrl() {
			return defaults.defaultCatalogUrl();
		}

		@Override
		public String getCatalogUrl() {
			return defaults.getCatalogUrl();
		}

		@Override
		public void setCatalogUrl(String url) {
			defaults.setCatalogUrl(url);
		}

		@Override
		public void start() {
			defaults.start();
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
			return CompletableFuture.completedFuture(null);
		}

		@Override
		public CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress) {
			return CompletableFuture.completedFuture(null);
		}

		@Override
		public CompletableFuture<Void> rollback(String pluginId, String targetVersion) {
			return CompletableFuture.completedFuture(null);
		}

		@Override
		public List<String> rollbackVersions(String pluginId) {
			return List.of();
		}

		@Override
		public void close() {
		}
	}

	private static final class InMemorySettings implements com.dsg.nexusmod.ui.SettingsService {
		private final Map<String, Map<String, String>> values = new java.util.HashMap<>();

		@Override
		public String get(String pluginId, String key, String defaultValue) {
			return values.getOrDefault(pluginId, Map.of()).getOrDefault(key, defaultValue);
		}

		@Override
		public void set(String pluginId, String key, String value) {
			values.computeIfAbsent(pluginId, k -> new java.util.HashMap<>()).put(key, value);
		}

		@Override
		public Map<String, String> getAll(String pluginId) {
			return Map.copyOf(values.getOrDefault(pluginId, Map.of()));
		}

		@Override
		public void register(com.dsg.nexusmod.ui.SettingsContributor contributor) {
		}

		@Override
		public List<com.dsg.nexusmod.ui.SettingsContributor> getContributors() {
			return List.of();
		}
	}

	private static final class FakePluginManagement implements PluginManagementUseCase {
		@Override
		public List<Plugin> bundles() {
			return List.of(new Plugin("demo", "1.0.0", PluginState.STARTED, "demo"));
		}

		@Override
		public List<Plugin> availablePlugins() {
			return List.of();
		}

		@Override
		public void copyInstallBundle(String canonicalPath) {
		}

		@Override
		public void disablePlugin(String pluginId) {
		}

		@Override
		public void enablePlugin(String pluginId) {
		}

		@Override
		public boolean isPluginDisabled(String pluginId) {
			return true;
		}

		@Override
		public void deleteBundle(String pluginId) {
		}

		@Override
		public PluginInstallService installService() {
			return null;
		}
	}
}
