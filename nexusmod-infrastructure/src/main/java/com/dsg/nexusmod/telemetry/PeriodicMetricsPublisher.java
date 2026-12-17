package com.dsg.nexusmod.telemetry;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Agenda a coleta periódica de métricas em thread virtual dedicada e publica o
 * snapshot no hub somente quando há assinante interessado. Intervalo {@code 0}
 * desliga a coleta periódica.
 */
public final class PeriodicMetricsPublisher implements AutoCloseable {

	private static final Logger log = LoggerFactory.getLogger(PeriodicMetricsPublisher.class);

	private final TelemetryHub hub;
	private final TelemetryMetricsSource source;
	private final Supplier<TelemetryConfig> configSupplier;
	private final AtomicLong sequence = new AtomicLong();
	private final AtomicBoolean started = new AtomicBoolean();
	private final AtomicBoolean closed = new AtomicBoolean();
	private volatile ScheduledExecutorService scheduler;

	/**
	 * Cria o publicador periódico.
	 *
	 * @param hub            hub de destino; não pode ser nulo
	 * @param source         fonte de coleta; não pode ser nula
	 * @param configSupplier fornecedor da configuração atual; nulo usa {@code hub::config}
	 */
	public PeriodicMetricsPublisher(TelemetryHub hub, TelemetryMetricsSource source,
			Supplier<TelemetryConfig> configSupplier) {
		if (hub == null || source == null) {
			throw new IllegalArgumentException("hub e source não podem ser nulos");
		}
		this.hub = hub;
		this.source = source;
		this.configSupplier = configSupplier == null ? hub::config : configSupplier;
	}

	/**
	 * Inicia o agendamento periódico. Idempotente.
	 */
	public void start() {
		if (!started.compareAndSet(false, true) || closed.get()) {
			return;
		}
		scheduler = Executors.newSingleThreadScheduledExecutor(
				Thread.ofVirtual().name("telemetry-metrics").factory());
		scheduleNext();
	}

	private void scheduleNext() {
		ScheduledExecutorService current = scheduler;
		if (current == null || closed.get()) {
			return;
		}
		TelemetryConfig config = currentConfig();
		if (!config.enabled() || config.metricsIntervalSeconds() <= 0) {
			return;
		}
		try {
			current.schedule(this::tick, config.metricsIntervalSeconds(), TimeUnit.SECONDS);
		} catch (RuntimeException e) {
			log.debug("Não foi possível agendar a próxima coleta de métricas", e);
		}
	}

	private void tick() {
		try {
			if (closed.get()) {
				return;
			}
			TelemetryConfig config = currentConfig();
			if (config.enabled() && config.metricsIntervalSeconds() > 0 && hub.hasMetricsSubscribers()) {
				MetricsSnapshot snapshot = source.collect(sequence.incrementAndGet(), config);
				hub.publishMetrics(snapshot);
			}
		} catch (Throwable t) {
			log.warn("Falha na coleta periódica de métricas", t);
		} finally {
			scheduleNext();
		}
	}

	/**
	 * Executa uma coleta e publicação imediata, se houver assinante de métricas.
	 * Exposto para pull/testes.
	 *
	 * @return snapshot publicado, ou {@code null} se nada foi coletado
	 */
	public MetricsSnapshot publishNow() {
		if (closed.get()) {
			return null;
		}
		TelemetryConfig config = currentConfig();
		if (!config.enabled() || !hub.hasMetricsSubscribers()) {
			return null;
		}
		MetricsSnapshot snapshot = source.collect(sequence.incrementAndGet(), config);
		hub.publishMetrics(snapshot);
		return snapshot;
	}

	private TelemetryConfig currentConfig() {
		try {
			TelemetryConfig config = configSupplier.get();
			return config == null ? TelemetryConfig.defaults() : config;
		} catch (RuntimeException e) {
			return TelemetryConfig.defaults();
		}
	}

	@Override
	public void close() {
		if (!closed.compareAndSet(false, true)) {
			return;
		}
		ScheduledExecutorService current = scheduler;
		scheduler = null;
		if (current != null) {
			current.shutdownNow();
		}
	}
}
