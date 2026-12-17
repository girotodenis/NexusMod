package com.dsg.nexusmod.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonObject;

/**
 * Testes do núcleo {@link TelemetryHub}: fan-out, filtros, redação, quotas,
 * isolamento de falhas, quarentena, backpressure, ciclo de vida e registro de
 * métricas de plugins.
 */
class TelemetryHubTest {

	private static final TelemetryConfig CONFIG = new TelemetryConfig(true, 30, TelemetryConfig.DEFAULT_SOURCES,
			Set.of(), Set.of(), 100, 1024, 4096, 20, 300);

	private static TelemetrySubscription auditOnly(int batchSize, long delayMillis) {
		return new TelemetrySubscription(Set.of(TelemetryKind.AUDIT), Set.of(), null, Severity.INFO, batchSize,
				delayMillis);
	}

	private static AuditRecord audit(String category, Severity severity, String actorType, String actorId) {
		return new AuditRecord(1_000, "", actorType, actorId, category, "ACTION", "", "", Outcome.SUCCESS,
				severity, "", "", "msg", JsonObject.empty(), 1);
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

	@Test
	void fanOutRespeitaFiltrosEEspécies() throws Exception {
		ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
		TelemetryHub hub = new TelemetryHub(CONFIG, Clock.systemUTC(), executor);
		try {
			List<AuditRecord> all = new CopyOnWriteArrayList<>();
			List<AuditRecord> filtered = new CopyOnWriteArrayList<>();
			List<MetricsSnapshot> metrics = new CopyOnWriteArrayList<>();
			hub.registerExporter("all", new TelemetryExporter() {
				@Override
				public TelemetrySubscription subscription() {
					return auditOnly(10, 0);
				}

				@Override
				public void onAudit(List<AuditRecord> batch) {
					all.addAll(batch);
				}
			});
			hub.registerExporter("filtered", new TelemetryExporter() {
				@Override
				public TelemetrySubscription subscription() {
					return new TelemetrySubscription(Set.of(TelemetryKind.AUDIT), Set.of("KEEP"), null,
							Severity.WARN, 10, 0);
				}

				@Override
				public void onAudit(List<AuditRecord> batch) {
					filtered.addAll(batch);
				}
			});
			hub.registerExporter("metrics", new TelemetryExporter() {
				@Override
				public TelemetrySubscription subscription() {
					return new TelemetrySubscription(Set.of(TelemetryKind.METRICS), Set.of(), null,
							Severity.INFO, 10, 0);
				}

				@Override
				public void onMetrics(MetricsSnapshot snapshot) {
					metrics.add(snapshot);
				}
			});

			assertTrue(hub.hasMetricsSubscribers());
			hub.publishAudit(audit("OTHER", Severity.INFO, "host", "host"));
			hub.publishAudit(audit("KEEP", Severity.WARN, "host", "host"));
			hub.publishAudit(audit("KEEP", Severity.INFO, "host", "host"));
			hub.publishMetrics(MetricsSnapshot.empty(1, 1));

			await(() -> all.size() == 3 && filtered.size() == 1 && metrics.size() == 1);
			assertEquals("KEEP", filtered.get(0).category());
			assertEquals(Severity.WARN, filtered.get(0).severity());
			assertEquals(3, hub.status().publishedAudit());
			assertEquals(1, hub.status().publishedMetrics());
			assertEquals(3, hub.status().activeExporters());
		} finally {
			hub.close(Duration.ofSeconds(1));
			executor.shutdownNow();
		}
	}

	@Test
	void ordemPorAssinanteEBatchingSaoPreservados() throws Exception {
		ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
		TelemetryHub hub = new TelemetryHub(CONFIG, Clock.systemUTC(), executor);
		List<List<AuditRecord>> batches = new CopyOnWriteArrayList<>();
		try {
			hub.registerExporter("batch", new TelemetryExporter() {
				@Override
				public TelemetrySubscription subscription() {
					return auditOnly(3, 0);
				}

				@Override
				public void onAudit(List<AuditRecord> batch) {
					batches.add(List.copyOf(batch));
				}
			});
			for (int i = 0; i < 7; i++) {
				hub.publishAudit(new AuditRecord(1_000 + i, "", "host", "host", "C", "A", "", "",
						Outcome.SUCCESS, Severity.INFO, "", "", "m" + i, JsonObject.empty(), 1));
			}
			await(() -> batches.stream().mapToInt(List::size).sum() == 7);
			List<String> messages = new ArrayList<>();
			for (List<AuditRecord> batch : batches) {
				assertTrue(batch.size() <= 3);
				for (AuditRecord record : batch) {
					messages.add(record.message());
				}
			}
			assertEquals(List.of("m0", "m1", "m2", "m3", "m4", "m5", "m6"), messages);
		} finally {
			hub.close(Duration.ofMillis(300));
			executor.shutdownNow();
		}
	}

	@Test
	void exportadorLentoNaoBloqueiaProdutorNemOutroExportador() throws Exception {
		ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
		TelemetryHub hub = new TelemetryHub(CONFIG, Clock.systemUTC(), executor);
		CountDownLatch slowStarted = new CountDownLatch(1);
		CountDownLatch releaseSlow = new CountDownLatch(1);
		CountDownLatch fastGot = new CountDownLatch(1);
		try {
			hub.registerExporter("slow", new TelemetryExporter() {
				@Override
				public TelemetrySubscription subscription() {
					return auditOnly(1, 0);
				}

				@Override
				public void onAudit(List<AuditRecord> batch) {
					slowStarted.countDown();
					try {
						releaseSlow.await(5, TimeUnit.SECONDS);
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
					}
				}
			});
			hub.registerExporter("fast", new TelemetryExporter() {
				@Override
				public TelemetrySubscription subscription() {
					return auditOnly(1, 0);
				}

				@Override
				public void onAudit(List<AuditRecord> batch) {
					fastGot.countDown();
				}
			});

			long start = System.nanoTime();
			hub.publishAudit(audit("C", Severity.INFO, "host", "host"));
			long publishMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
			assertTrue(publishMillis < 200, "publishAudit bloqueou por " + publishMillis + "ms");
			assertTrue(slowStarted.await(3, TimeUnit.SECONDS));
			assertTrue(fastGot.await(3, TimeUnit.SECONDS));
		} finally {
			releaseSlow.countDown();
			hub.close(Duration.ofMillis(300));
			executor.shutdownNow();
		}
	}

	@Test
	void redigeMetadadosSensiveisELimitaTamanho() throws Exception {
		ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
		TelemetryConfig config = new TelemetryConfig(true, 30, TelemetryConfig.DEFAULT_SOURCES, Set.of(), Set.of(),
				100, 20, 300, 20, 300);
		TelemetryHub hub = new TelemetryHub(config, Clock.systemUTC(), executor);
		List<AuditRecord> received = new CopyOnWriteArrayList<>();
		try {
			hub.registerExporter("capture", new TelemetryExporter() {
				@Override
				public TelemetrySubscription subscription() {
					return auditOnly(1, 0);
				}

				@Override
				public void onAudit(List<AuditRecord> batch) {
					received.addAll(batch);
				}
			});
			JsonObject metadata = JsonObject.builder()
					.put("password", "segredo")
					.put("apiKey", "abc")
					.put("url", "https://user:pass@example.com/path?token=1")
					.put("nested", JsonObject.builder().put("authorization", "Bearer x").build())
					.build();
			AuditRecord record = new AuditRecord(1, "", "host", "host", "C", "A", "", "", Outcome.SUCCESS,
					Severity.INFO, "", "", "mensagem muito longa para ser truncada", metadata, 1);
			hub.publishAudit(record);
			await(() -> received.size() == 1);
			AuditRecord safe = received.get(0);
			assertEquals(20, safe.message().length());
			assertEquals("***", safe.metadata().getString("password").orElse(""));
			assertEquals("***", safe.metadata().getString("apiKey").orElse(""));
			assertEquals("https://example.com/path", safe.metadata().getString("url").orElse(""));
			assertEquals("***", safe.metadata().getObject("nested").orElseThrow().getString("authorization").orElse(""));

			StringBuilder big = new StringBuilder();
			for (int i = 0; i < 600; i++) {
				big.append('z');
			}
			JsonObject huge = JsonObject.builder().put("blob", big.toString()).build();
			hub.publishAudit(new AuditRecord(1, "", "host", "host", "C", "A", "", "", Outcome.SUCCESS,
					Severity.INFO, "", "", "ok", huge, 1));
			await(() -> received.size() == 2);
			assertTrue(received.get(1).metadata().getBoolean("truncated").orElse(false));
		} finally {
			hub.close(Duration.ofMillis(300));
			executor.shutdownNow();
		}
	}

	@Test
	void quotaPorPluginDescartaExcedentesEContabiliza() throws Exception {
		ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
		MutableClock clock = new MutableClock(10_000);
		TelemetryConfig config = new TelemetryConfig(true, 30, TelemetryConfig.DEFAULT_SOURCES, Set.of(), Set.of(),
				100, 1024, 4096, 2, 300);
		TelemetryHub hub = new TelemetryHub(config, clock, executor);
		List<AuditRecord> received = new CopyOnWriteArrayList<>();
		try {
			hub.registerExporter("cap", new TelemetryExporter() {
				@Override
				public TelemetrySubscription subscription() {
					return auditOnly(1, 0);
				}

				@Override
				public void onAudit(List<AuditRecord> batch) {
					received.addAll(batch);
				}
			});
			TelemetryPort port = hub.producerPort("demo");
			AuditRecord base = new AuditRecord(0, "", "plugin", "outro", "C", "A", "", "", Outcome.SUCCESS,
					Severity.INFO, "", "", "m", JsonObject.empty(), 1);
			for (int i = 0; i < 5; i++) {
				port.audit(base);
			}
			await(() -> received.size() == 2);
			assertEquals(3, hub.status().dropped());
			AuditRecord delivered = received.get(0);
			assertEquals("demo", delivered.actorId());
			assertEquals("plugin", delivered.actorType());
			assertEquals("demo", delivered.sessionId());
			assertNotNull(delivered.correlationId());
			assertTrue(delivered.correlationId().length() > 10);
			assertFalse(delivered.appVersion().isBlank());
			assertEquals(10_000, delivered.timestampEpochMs());

			clock.advanceMillis(1_000);
			port.audit(base);
			await(() -> received.size() == 3);
		} finally {
			hub.close(Duration.ofMillis(300));
			executor.shutdownNow();
		}
	}

	@Test
	void falhasIsoladasColocamExportadorEmQuarentenaECloseRespeitaTimeout() throws Exception {
		ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
		TelemetryHub hub = new TelemetryHub(CONFIG, Clock.systemUTC(), executor);
		try {
			hub.registerExporter("broken", new TelemetryExporter() {
				@Override
				public TelemetrySubscription subscription() {
					return auditOnly(1, 0);
				}

				@Override
				public void onAudit(List<AuditRecord> batch) {
					throw new IllegalStateException("falha");
				}
			});
			for (int i = 0; i < TelemetryHub.QUARANTINE_FAILURE_THRESHOLD; i++) {
				hub.publishAudit(audit("C", Severity.INFO, "host", "host"));
				int expected = i + 1;
				await(() -> hub.status().failures() >= expected);
			}
			await(() -> hub.status().quarantinedExporters() == 1);
			assertEquals(0, hub.status().activeExporters());
			assertFalse(hub.hasMetricsSubscribers());

			CountDownLatch flushBlocked = new CountDownLatch(1);
			CountDownLatch releaseFlush = new CountDownLatch(1);
			hub.registerExporter("stuck", new TelemetryExporter() {
				@Override
				public TelemetrySubscription subscription() {
					return new TelemetrySubscription(Set.of(TelemetryKind.METRICS), Set.of(), null, Severity.INFO,
							1, 0);
				}

				@Override
				public void flush() {
					flushBlocked.countDown();
					try {
						releaseFlush.await(5, TimeUnit.SECONDS);
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
					}
				}
			});
			long start = System.nanoTime();
			hub.close(Duration.ofMillis(150));
			long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
			assertTrue(flushBlocked.await(2, TimeUnit.SECONDS));
			assertTrue(elapsed < 1500, "close demorou " + elapsed + "ms");
			hub.close(Duration.ofMillis(10));
			releaseFlush.countDown();
		} finally {
			executor.shutdownNow();
		}
	}

	@Test
	void metricasDePluginsTemNamespaceLimitesEConsultaSnapshot() {
		ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
		TelemetryHub hub = new TelemetryHub(CONFIG, Clock.systemUTC(), executor);
		try {
			TelemetryPort port = hub.producerPort("demo");
			port.counter("commands", Map.of("operation", "run")).increment();
			port.counter("commands", Map.of("operation", "run")).increment();
			port.counter("commands", Map.of("operation", "run")).add(-10);
			port.counter("plugin.outro.proibido").increment();
			port.counter("invalida", Map.of("userId", "1")).increment();
			Gauge gauge = port.gauge("queue", () -> 7, Map.of());
			Timer timer = port.timer("latency", Map.of());
			timer.record(Duration.ofMillis(1000));
			timer.record(Duration.ofMillis(2000));
			hub.hostPort().counter("host.up", Map.of()).increment();

			Map<String, Double> counters = hub.snapshotCounters();
			assertEquals(2.0, counters.get("plugin.demo.commands{operation=run}"));
			assertEquals(1.0, counters.get("host.up"));
			assertTrue(counters.keySet().stream().noneMatch(key -> key.contains("proibido")));
			assertTrue(counters.keySet().stream().noneMatch(key -> key.contains("userId")));
			TimerStats stats = hub.snapshotTimers().get("plugin.demo.latency");
			assertEquals(2, stats.count());
			assertEquals(3000.0, stats.totalMillis());
			assertEquals(2000.0, stats.maxMillis());
			assertEquals(1500.0, stats.meanMillis());
			assertEquals(7.0, hub.snapshotGauges().get("plugin.demo.queue"));
			gauge.close();
			assertFalse(hub.snapshotGauges().containsKey("plugin.demo.queue"));

			for (int i = 0; i < TelemetryHub.MAX_DISTINCT_TAG_SERIES + 5; i++) {
				port.counter("series", Map.of("operation", "op" + i)).increment();
			}
			long distinct = hub.snapshotCounters().keySet().stream()
					.filter(key -> key.startsWith("plugin.demo.series{")).count();
			assertEquals(TelemetryHub.MAX_DISTINCT_TAG_SERIES, distinct);
			assertTrue(hub.status().dropped() > 0);
		} finally {
			hub.close(Duration.ofMillis(300));
			executor.shutdownNow();
		}
	}

	@Test
	void allowlistDeExportadoresECicloDeVida() throws Exception {
		ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
		TelemetryConfig config = new TelemetryConfig(true, 30, TelemetryConfig.DEFAULT_SOURCES, Set.of(),
				Set.of("allowed"), 100, 1024, 4096, 20, 300);
		TelemetryHub hub = new TelemetryHub(config, Clock.systemUTC(), executor);
		AtomicBoolean closedCalled = new AtomicBoolean();
		try {
			TelemetryExporter exporter = new TelemetryExporter() {
				@Override
				public TelemetrySubscription subscription() {
					return new TelemetrySubscription(Set.of(TelemetryKind.AUDIT), Set.of(), null, Severity.INFO,
							1, 0);
				}

				@Override
				public void close() {
					closedCalled.set(true);
				}
			};
			hub.start();
			assertTrue(hub.isStarted());
			assertFalse(hub.registerExporter("blocked", exporter));
			assertTrue(hub.registerExporter("allowed", exporter));
			hub.unregisterExporter("allowed");
			assertEquals(0, hub.exporterCount());
			await(() -> closedCalled.get());
			hub.unregisterExporter("allowed");
			hub.unregisterExporter("inexistente");
			hub.close();
			hub.close();
		} finally {
			executor.shutdownNow();
		}
	}

	@Test
	void telemetriaDesligadaIgnoraPublicacoesERegistros() {
		ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
		TelemetryConfig disabled = new TelemetryConfig(false, 30, TelemetryConfig.DEFAULT_SOURCES, Set.of(), Set.of(),
				100, 1024, 4096, 20, 300);
		TelemetryHub hub = new TelemetryHub(disabled, Clock.systemUTC(), executor);
		try {
			assertFalse(hub.registerExporter("demo", new TelemetryExporter() {
			}));
			hub.publishAudit(audit("C", Severity.INFO, "host", "host"));
			hub.publishMetrics(MetricsSnapshot.empty(1, 1));
			assertFalse(hub.hasMetricsSubscribers());
			TelemetryStatus status = hub.status();
			assertEquals(0, status.publishedAudit());
			assertEquals(0, status.publishedMetrics());
			assertEquals(0, status.dropped());
			assertNotNull(TelemetryStatusProvider.empty().status());
		} finally {
			executor.shutdownNow();
		}
	}

	private static final class MutableClock extends Clock {
		private final AtomicLong millis;

		private MutableClock(long initial) {
			this.millis = new AtomicLong(initial);
		}

		void advanceMillis(long delta) {
			millis.addAndGet(delta);
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return Instant.ofEpochMilli(millis.get());
		}

		@Override
		public long millis() {
			return millis.get();
		}
	}
}
