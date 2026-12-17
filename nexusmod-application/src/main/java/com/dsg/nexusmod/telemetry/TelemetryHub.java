package com.dsg.nexusmod.telemetry;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.DoubleAdder;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.osgi.AppInfo;

/**
 * Núcleo em memória de distribuição de telemetria do host.
 *
 * <p>Responsabilidades: registro de exportadores com assinatura própria,
 * redação e filtragem de auditoria, distribuição assíncrona em lote por
 * assinante com fila limitada, backpressure com contadores de descarte,
 * isolamento de falhas e quarentena, quota de produção por plugin, registro de
 * métricas produzidas por plugins e ciclo de vida idempotente com drenagem
 * limitada por timeout.</p>
 *
 * <p>Não mantém dependência de Swing, JDBC ou rede. O relógio e o executor de
 * entrega são injetáveis para testes.</p>
 */
public class TelemetryHub implements TelemetryStatusProvider, AutoCloseable {

	/** Quantidade de falhas consecutivas que leva o exportador à quarentena. */
	public static final int QUARANTINE_FAILURE_THRESHOLD = 5;
	/** Limite de combinações distintas de tags por nome de métrica. */
	public static final int MAX_DISTINCT_TAG_SERIES = 100;
	/** Tamanho máximo de nome/tag/valor aceito no registro de métricas. */
	public static final int MAX_NAME_LENGTH = 160;
	/** Tamanho máximo de valor de tag. */
	public static final int MAX_TAG_VALUE_LENGTH = 128;

	private static final System.Logger log = System.getLogger(TelemetryHub.class.getName());
	private static final Set<String> EXACT_TAG_KEYS = Set.of("plugin", "operation", "source", "error", "result",
			"status", "category", "action", "outcome", "metric");
	private static final String[] TAG_KEY_PREFIXES = { "plugin.", "operation.", "source.", "error.", "result.",
			"host.", "telemetry." };

	private final Clock clock;
	private final Executor executor;
	private final boolean ownExecutor;
	private final ConcurrentMap<String, Subscriber> subscribers = new ConcurrentHashMap<>();
	private final ConcurrentMap<String, CounterImpl> counters = new ConcurrentHashMap<>();
	private final ConcurrentMap<String, TimerImpl> timers = new ConcurrentHashMap<>();
	private final ConcurrentMap<String, GaugeImpl> gauges = new ConcurrentHashMap<>();
	private final ConcurrentMap<String, Set<String>> tagSeries = new ConcurrentHashMap<>();
	private final ConcurrentMap<String, TokenBucket> quotas = new ConcurrentHashMap<>();
	private final AtomicLong publishedAudit = new AtomicLong();
	private final AtomicLong publishedMetrics = new AtomicLong();
	private final AtomicLong dropped = new AtomicLong();
	private final AtomicLong failures = new AtomicLong();
	private final AtomicLong lastLatencyMillis = new AtomicLong();
	private final AtomicBoolean started = new AtomicBoolean();
	private final AtomicBoolean closed = new AtomicBoolean();
	private volatile TelemetryConfig config;

	/**
	 * Cria o hub com executor de threads virtuais próprio.
	 *
	 * @param config configuração efetiva; não pode ser nula
	 * @param clock  relógio usado em timestamps e quotas; não pode ser nulo
	 */
	public TelemetryHub(TelemetryConfig config, Clock clock) {
		this(config, clock, Executors.newVirtualThreadPerTaskExecutor(), true);
	}

	/**
	 * Cria o hub com executor de entrega injetado (não é encerrado pelo hub).
	 *
	 * @param config   configuração efetiva; não pode ser nula
	 * @param clock    relógio usado em timestamps e quotas; não pode ser nulo
	 * @param executor executor onde os workers de entrega rodam; não pode ser nulo
	 */
	public TelemetryHub(TelemetryConfig config, Clock clock, Executor executor) {
		this(config, clock, executor, false);
	}

	private TelemetryHub(TelemetryConfig config, Clock clock, Executor executor, boolean ownExecutor) {
		this.config = Objects.requireNonNull(config, "config");
		this.clock = Objects.requireNonNull(clock, "clock");
		this.executor = Objects.requireNonNull(executor, "executor");
		this.ownExecutor = ownExecutor;
	}

	/**
	 * Atualiza a configuração efetiva (por exemplo, após alteração via
	 * configurações globais).
	 *
	 * @param newConfig nova configuração; {@code null} é ignorado
	 */
	public void setConfig(TelemetryConfig newConfig) {
		if (newConfig != null) {
			this.config = newConfig;
		}
	}

	/**
	 * Retorna a configuração efetiva atual.
	 *
	 * @return configuração atual
	 */
	public TelemetryConfig config() {
		return config;
	}

	/**
	 * Marca o hub como iniciado. Idempotente.
	 */
	public void start() {
		started.set(true);
	}

	/**
	 * Informa se o hub foi iniciado.
	 *
	 * @return {@code true} após {@link #start()}
	 */
	public boolean isStarted() {
		return started.get();
	}

	/**
	 * Registra um exportador associado a um plugin. Se a telemetria estiver
	 * desligada ou o plugin não estiver na allowlist, o registro é recusado.
	 * Substitui registro anterior do mesmo plugin, encerrando-o.
	 *
	 * @param pluginId identificador do plugin exportador
	 * @param exporter exportador de telemetria
	 * @return {@code true} se registrado
	 */
	public boolean registerExporter(String pluginId, TelemetryExporter exporter) {
		if (pluginId == null || pluginId.isBlank() || exporter == null || closed.get()) {
			return false;
		}
		TelemetryConfig cfg = config;
		if (!cfg.enabled()) {
			log.log(System.Logger.Level.DEBUG, "Registro de exportador '" + pluginId
					+ "' ignorado: telemetria desligada");
			return false;
		}
		if (!cfg.isExporterAllowed(pluginId)) {
			log.log(System.Logger.Level.WARNING, "Exportador '" + pluginId
					+ "' bloqueado por telemetry.exporters.enabled");
			return false;
		}
		TelemetrySubscription subscription;
		try {
			subscription = exporter.subscription();
		} catch (Throwable t) {
			log.log(System.Logger.Level.WARNING, "Falha ao ler assinatura do exportador '" + pluginId + "'", t);
			return false;
		}
		if (subscription == null) {
			subscription = TelemetrySubscription.defaults();
		}
		Subscriber previous = subscribers.put(pluginId, new Subscriber(pluginId, exporter, subscription));
		if (previous != null) {
			previous.shutdown(TimeUnit.MILLISECONDS.toNanos(cfg.closeTimeoutMillis()));
		}
		return true;
	}

	/**
	 * Remove o exportador do plugin, executando {@code flush()} e {@code close()}
	 * com o timeout configurado. Idempotente e tolerante a falhas do exportador.
	 *
	 * @param pluginId identificador do plugin
	 */
	public void unregisterExporter(String pluginId) {
		if (pluginId == null) {
			return;
		}
		Subscriber removed = subscribers.remove(pluginId);
		if (removed != null) {
			removed.shutdown(TimeUnit.MILLISECONDS.toNanos(config.closeTimeoutMillis()));
		}
	}

	/**
	 * Publica um registro de auditoria, aplicando allowlist de categorias,
	 * quota por plugin produtor, redação e filtros de cada assinante.
	 *
	 * @param record registro de auditoria; {@code null} é ignorado
	 */
	public void publishAudit(AuditRecord record) {
		if (record == null || closed.get()) {
			return;
		}
		TelemetryConfig cfg = config;
		if (!cfg.enabled()) {
			return;
		}
		if (!cfg.auditCategories().isEmpty() && !cfg.auditCategories().contains(record.category())) {
			dropped.incrementAndGet();
			return;
		}
		if ("plugin".equalsIgnoreCase(record.actorType()) && !allowQuota(record.actorId(), cfg)) {
			dropped.incrementAndGet();
			return;
		}
		AuditRecord safe;
		try {
			safe = sanitize(record, cfg);
		} catch (RuntimeException e) {
			dropped.incrementAndGet();
			return;
		}
		publishedAudit.incrementAndGet();
		for (Subscriber subscriber : subscribers.values()) {
			if (!cfg.isExporterAllowed(subscriber.pluginId)) {
				continue;
			}
			if (!subscriber.subscription.acceptsAudit(safe)) {
				continue;
			}
			if (!subscriber.enqueueEnvelope(Envelope.audit(safe))) {
				dropped.incrementAndGet();
			}
		}
	}

	/**
	 * Publica um snapshot de métricas para os assinantes interessados.
	 *
	 * @param snapshot snapshot de métricas; {@code null} é ignorado
	 */
	public void publishMetrics(MetricsSnapshot snapshot) {
		TelemetryConfig cfg = config;
		if (snapshot == null || closed.get() || !cfg.enabled()) {
			return;
		}
		publishedMetrics.incrementAndGet();
		for (Subscriber subscriber : subscribers.values()) {
			if (!cfg.isExporterAllowed(subscriber.pluginId)) {
				continue;
			}
			if (!subscriber.subscription.acceptsMetrics(snapshot)) {
				continue;
			}
			if (!subscriber.enqueueEnvelope(Envelope.metrics(snapshot))) {
				dropped.incrementAndGet();
			}
		}
	}

	/**
	 * Informa se existe ao menos um exportador ativo interessado em métricas.
	 *
	 * @return {@code true} se há assinante de métricas não bloqueado
	 */
	public boolean hasMetricsSubscribers() {
		TelemetryConfig cfg = config;
		if (closed.get() || !cfg.enabled()) {
			return false;
		}
		for (Subscriber subscriber : subscribers.values()) {
			if (!subscriber.quarantined && cfg.isExporterAllowed(subscriber.pluginId)
					&& subscriber.subscription.acceptsKind(TelemetryKind.METRICS)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Retorna o número de exportadores registrados (incluindo quarentenados).
	 *
	 * @return quantidade de exportadores ativos no mapa
	 */
	public int exporterCount() {
		return subscribers.size();
	}

	@Override
	public TelemetryStatus status() {
		int active = 0;
		int quarantined = 0;
		for (Subscriber subscriber : subscribers.values()) {
			if (subscriber.quarantined) {
				quarantined++;
			} else {
				active++;
			}
		}
		return new TelemetryStatus(active, quarantined, publishedAudit.get(), publishedMetrics.get(),
				dropped.get(), failures.get(), lastLatencyMillis.get());
	}

	/**
	 * Retorna os contadores atuais para montagem de snapshot.
	 *
	 * @return mapa imutável nome/tags -&gt; valor
	 */
	public Map<String, Double> snapshotCounters() {
		Map<String, Double> result = new TreeMap<>();
		counters.forEach((key, value) -> result.put(key, value.value()));
		return Collections.unmodifiableMap(result);
	}

	/**
	 * Retorna as estatísticas atuais de timers para montagem de snapshot.
	 *
	 * @return mapa imutável nome/tags -&gt; estatísticas
	 */
	public Map<String, TimerStats> snapshotTimers() {
		Map<String, TimerStats> result = new TreeMap<>();
		timers.forEach((key, value) -> result.put(key, value.stats()));
		return Collections.unmodifiableMap(result);
	}

	/**
	 * Avalia os gauges registrados para montagem de snapshot.
	 *
	 * @return mapa imutável nome/tags -&gt; valor atual
	 */
	public Map<String, Double> snapshotGauges() {
		Map<String, Double> result = new TreeMap<>();
		gauges.forEach((key, value) -> {
			Double evaluated = value.evaluate();
			if (evaluated != null) {
				result.put(key, evaluated);
			}
		});
		return Collections.unmodifiableMap(result);
	}

	/**
	 * Cria uma porta vinculada a um plugin, atribuindo automaticamente
	 * {@code pluginId}, sessão, namespace de métricas e quota.
	 *
	 * @param pluginId identificador do plugin produtor
	 * @return porta de produção; nunca {@code null}
	 */
	public TelemetryPort producerPort(String pluginId) {
		return producerPort(pluginId, pluginId);
	}

	/**
	 * Cria uma porta vinculada a um plugin com sessão explícita.
	 *
	 * @param pluginId  identificador do plugin produtor
	 * @param sessionId identificador de sessão atribuído aos registros
	 * @return porta de produção; nunca {@code null}
	 */
	public TelemetryPort producerPort(String pluginId, String sessionId) {
		String normalized = pluginId == null ? "" : pluginId;
		String session = sessionId == null ? normalized : sessionId;
		return new Port(normalized, session, true);
	}

	/**
	 * Cria uma porta para o próprio host (ator {@code host}).
	 *
	 * @return porta de produção do host
	 */
	public TelemetryPort hostPort() {
		return new Port("host", "host", false);
	}

	/**
	 * Encerra o hub com o timeout configurado. Idempotente.
	 */
	@Override
	public void close() {
		close(Duration.ofMillis(config.closeTimeoutMillis()));
	}

	/**
	 * Encerra o hub, removendo assinantes e executando flush/close de cada
	 * exportador dentro do prazo informado. Idempotente.
	 *
	 * @param timeout tempo máximo total de drenagem; {@code null} equivale a zero
	 */
	public void close(Duration timeout) {
		if (!closed.compareAndSet(false, true)) {
			return;
		}
		long timeoutNanos = timeout == null || timeout.isNegative() ? 0 : timeout.toNanos();
		long deadline = System.nanoTime() + timeoutNanos;
		List<Subscriber> all = new ArrayList<>(subscribers.values());
		subscribers.clear();
		for (Subscriber subscriber : all) {
			subscriber.shutdown(Math.max(0, deadline - System.nanoTime()));
		}
		counters.clear();
		timers.clear();
		gauges.clear();
		tagSeries.clear();
		quotas.clear();
		if (ownExecutor && executor instanceof java.util.concurrent.ExecutorService service) {
			service.shutdownNow();
		}
	}

	private AuditRecord sanitize(AuditRecord record, TelemetryConfig cfg) {
		String message = record.message();
		int maxMessage = cfg.messageMaxLength();
		if (message.length() > maxMessage) {
			message = message.substring(0, maxMessage);
		}
		JsonObject metadata = TelemetryRedactor.redact(record.metadata(), cfg.metadataMaxBytes());
		if (metadata.equals(record.metadata()) && message.equals(record.message())) {
			return record;
		}
		return new AuditRecord(record.timestampEpochMs(), record.sessionId(), record.actorType(), record.actorId(),
				record.category(), record.action(), record.targetType(), record.targetId(), record.outcome(),
				record.severity(), record.correlationId(), record.appVersion(), message, metadata,
				record.schemaVersion());
	}

	private boolean allowQuota(String producer, TelemetryConfig cfg) {
		if (producer == null || producer.isBlank()) {
			return true;
		}
		TokenBucket bucket = quotas.computeIfAbsent(producer,
				id -> new TokenBucket(cfg.pluginEventsPerSecond(), clock));
		return bucket.tryAcquire();
	}

	private Counter counter(String pluginId, String rawName, Map<String, String> rawTags) {
		if (closed.get() || !config.enabled()) {
			return Counter.noop();
		}
		MetricKey key = metricKey(pluginId, rawName, rawTags);
		if (key == null) {
			dropped.incrementAndGet();
			return Counter.noop();
		}
		return counters.computeIfAbsent(key.value(), k -> new CounterImpl());
	}

	private Gauge gauge(String pluginId, String rawName, Supplier<Number> supplier, Map<String, String> rawTags) {
		if (closed.get() || !config.enabled() || supplier == null) {
			return Gauge.noop();
		}
		MetricKey key = metricKey(pluginId, rawName, rawTags);
		if (key == null) {
			dropped.incrementAndGet();
			return Gauge.noop();
		}
		GaugeImpl created = new GaugeImpl(key.value(), supplier);
		GaugeImpl previous = gauges.put(key.value(), created);
		if (previous != null) {
			previous.close();
		}
		return created;
	}

	private Timer timer(String pluginId, String rawName, Map<String, String> rawTags) {
		if (closed.get() || !config.enabled()) {
			return Timer.noop();
		}
		MetricKey key = metricKey(pluginId, rawName, rawTags);
		if (key == null) {
			dropped.incrementAndGet();
			return Timer.noop();
		}
		return timers.computeIfAbsent(key.value(), k -> new TimerImpl());
	}

	private MetricKey metricKey(String pluginId, String rawName, Map<String, String> rawTags) {
		String name = normalizeName(pluginId, rawName);
		if (name == null) {
			return null;
		}
		Map<String, String> tags = sanitizeTags(rawTags);
		if (tags == null) {
			return null;
		}
		if (!tags.isEmpty()) {
			Set<String> signatures = tagSeries.computeIfAbsent(name, k -> ConcurrentHashMap.newKeySet());
			String signature = tags.toString();
			if (!signatures.contains(signature) && signatures.size() >= MAX_DISTINCT_TAG_SERIES) {
				return null;
			}
			signatures.add(signature);
		}
		return new MetricKey(formatKey(name, tags));
	}

	private String normalizeName(String pluginId, String rawName) {
		if (rawName == null || rawName.isBlank()) {
			return null;
		}
		String sanitized = sanitizeSegment(rawName);
		if (sanitized.isEmpty()) {
			return null;
		}
		if (pluginId == null || pluginId.isBlank()) {
			return sanitized;
		}
		String prefix = "plugin." + sanitizeSegment(pluginId) + ".";
		if (sanitized.startsWith("plugin.")) {
			if (!sanitized.startsWith(prefix) || sanitized.length() == prefix.length()) {
				return null;
			}
			String rest = sanitized.substring(prefix.length());
			if (rest.isBlank()) {
				return null;
			}
			return truncate(prefix + rest, MAX_NAME_LENGTH);
		}
		return truncate(prefix + sanitized, MAX_NAME_LENGTH);
	}

	private static String sanitizeSegment(String value) {
		StringBuilder result = new StringBuilder(Math.min(value.length(), MAX_NAME_LENGTH));
		for (int i = 0; i < value.length() && result.length() < MAX_NAME_LENGTH; i++) {
			char c = value.charAt(i);
			if (Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == '.') {
				result.append(c);
			} else if (Character.isWhitespace(c)) {
				result.append('_');
			}
		}
		return result.toString().replaceAll("^\\.+|\\.+$", "");
	}

	private static String truncate(String value, int max) {
		return value.length() <= max ? value : value.substring(0, max);
	}

	private static Map<String, String> sanitizeTags(Map<String, String> rawTags) {
		if (rawTags == null || rawTags.isEmpty()) {
			return Map.of();
		}
		Map<String, String> sorted = new LinkedHashMap<>();
		for (Map.Entry<String, String> entry : new TreeMap<>(rawTags).entrySet()) {
			String key = entry.getKey();
			if (!isAllowedTagKey(key)) {
				return null;
			}
			String value = entry.getValue() == null ? "" : entry.getValue();
			if (value.length() > MAX_TAG_VALUE_LENGTH) {
				value = value.substring(0, MAX_TAG_VALUE_LENGTH);
			}
			sorted.put(key, value);
		}
		return sorted;
	}

	private static boolean isAllowedTagKey(String key) {
		if (key == null || key.isBlank()) {
			return false;
		}
		String lower = key.toLowerCase(java.util.Locale.ROOT);
		if (EXACT_TAG_KEYS.contains(lower)) {
			return true;
		}
		for (String prefix : TAG_KEY_PREFIXES) {
			if (lower.startsWith(prefix)) {
				return true;
			}
		}
		return false;
	}

	private static String formatKey(String name, Map<String, String> tags) {
		if (tags.isEmpty()) {
			return name;
		}
		StringBuilder builder = new StringBuilder(name).append('{');
		boolean first = true;
		for (Map.Entry<String, String> entry : tags.entrySet()) {
			if (!first) {
				builder.append(',');
			}
			first = false;
			builder.append(entry.getKey()).append('=').append(entry.getValue());
		}
		return builder.append('}').toString();
	}

	private enum EnvelopeType {
		AUDIT,
		METRICS
	}

	private record Envelope(EnvelopeType type, Object payload) {
		static Envelope audit(AuditRecord record) {
			return new Envelope(EnvelopeType.AUDIT, record);
		}

		static Envelope metrics(MetricsSnapshot snapshot) {
			return new Envelope(EnvelopeType.METRICS, snapshot);
		}
	}

	private record Delivery(boolean audit, List<AuditRecord> auditBatch, MetricsSnapshot metrics) {
		static Delivery audit(List<AuditRecord> batch) {
			return new Delivery(true, List.copyOf(batch), null);
		}

		static Delivery metrics(MetricsSnapshot snapshot) {
			return new Delivery(false, null, snapshot);
		}
	}

	private record MetricKey(String value) {
	}

	private static final class CounterImpl implements Counter {
		private final DoubleAdder value = new DoubleAdder();

		@Override
		public void increment() {
			value.add(1);
		}

		@Override
		public void add(double delta) {
			if (Double.isFinite(delta) && delta > 0) {
				value.add(delta);
			}
		}

		double value() {
			double current = value.sum();
			return Double.isFinite(current) ? Math.max(0, current) : 0;
		}
	}

	private static final class TimerImpl implements Timer {
		private final LongAdder count = new LongAdder();
		private final DoubleAdder totalMillis = new DoubleAdder();
		private final AtomicLong maxNanos = new AtomicLong();

		@Override
		public void record(Duration duration) {
			if (duration == null || duration.isNegative()) {
				return;
			}
			long nanos = duration.toNanos();
			count.increment();
			totalMillis.add(nanos / 1_000_000.0);
			maxNanos.accumulateAndGet(nanos, Math::max);
		}

		TimerStats stats() {
			long totals = count.sum();
			return new TimerStats(totals, totalMillis.sum(), maxNanos.get() / 1_000_000.0);
		}
	}

	private final class GaugeImpl implements Gauge {
		private final String key;
		private final Supplier<Number> supplier;
		private final AtomicBoolean closedGauge = new AtomicBoolean();

		private GaugeImpl(String key, Supplier<Number> supplier) {
			this.key = key;
			this.supplier = supplier;
		}

		Double evaluate() {
			if (closedGauge.get()) {
				return null;
			}
			try {
				Number number = supplier.get();
				if (number == null) {
					return null;
				}
				double value = number.doubleValue();
				return Double.isFinite(value) ? value : null;
			} catch (Throwable t) {
				return null;
			}
		}

		@Override
		public void close() {
			if (closedGauge.compareAndSet(false, true)) {
				gauges.remove(key, this);
			}
		}
	}

	private static final class TokenBucket {
		private final int ratePerSecond;
		private final Clock clock;
		private double tokens;
		private long lastRefillMillis;

		TokenBucket(int ratePerSecond, Clock clock) {
			this.ratePerSecond = Math.max(1, ratePerSecond);
			this.clock = clock;
			this.tokens = this.ratePerSecond;
			this.lastRefillMillis = clock.millis();
		}

		synchronized boolean tryAcquire() {
			long now = clock.millis();
			long elapsed = Math.max(0, now - lastRefillMillis);
			if (elapsed > 0) {
				double refill = elapsed * ratePerSecond / 1000.0;
				tokens = Math.min(ratePerSecond, tokens + refill);
				lastRefillMillis = now;
			}
			if (tokens >= 1.0) {
				tokens -= 1.0;
				return true;
			}
			return false;
		}
	}

	private final class Subscriber {
		private final String pluginId;
		private final TelemetrySubscription subscription;
		private final int maxRecords;
		private final ReentrantLock lock = new ReentrantLock();
		private final Condition notEmpty = lock.newCondition();
		private final ArrayDeque<Envelope> queue = new ArrayDeque<>();
		private volatile TelemetryExporter exporter;
		private volatile boolean closedSubscriber;
		private volatile boolean quarantined;
		private boolean workerScheduled;
		private volatile Thread workerThread;
		private int consecutiveFailures;

		private Subscriber(String pluginId, TelemetryExporter exporter, TelemetrySubscription subscription) {
			this.pluginId = pluginId;
			this.exporter = exporter;
			this.subscription = subscription;
			this.maxRecords = Math.max(1, config.queueMaxRecords());
		}

		boolean enqueueEnvelope(Envelope envelope) {
			boolean schedule = false;
			lock.lock();
			try {
				if (closedSubscriber || quarantined) {
					return false;
				}
				if (queue.size() >= maxRecords) {
					return false;
				}
				queue.addLast(envelope);
				notEmpty.signal();
				if (!workerScheduled) {
					workerScheduled = true;
					schedule = true;
				}
			} finally {
				lock.unlock();
			}
			if (schedule) {
				scheduleWorker();
			}
			return true;
		}

		private void scheduleWorker() {
			try {
				executor.execute(this::runLoop);
			} catch (RejectedExecutionException e) {
				lock.lock();
				try {
					workerScheduled = false;
					queue.clear();
				} finally {
					lock.unlock();
				}
				log.log(System.Logger.Level.WARNING, "Executor de telemetria recusou entrega do exportador '"
						+ pluginId + "'", e);
			}
		}

		private void runLoop() {
			workerThread = Thread.currentThread();
			try {
				loopDelivery();
			} finally {
				workerThread = null;
			}
		}

		private void loopDelivery() {
			while (true) {
				Delivery delivery = pollDelivery();
				if (delivery == null) {
					lock.lock();
					try {
						if (closedSubscriber && queue.isEmpty()) {
							workerScheduled = false;
							return;
						}
						if (queue.isEmpty()) {
							workerScheduled = false;
							return;
						}
					} finally {
						lock.unlock();
					}
					resumeWorker();
					return;
				}
				deliver(delivery);
			}
		}

		private void resumeWorker() {
			boolean schedule = false;
			lock.lock();
			try {
				if (!workerScheduled && !queue.isEmpty() && !closedSubscriber && !quarantined) {
					workerScheduled = true;
					schedule = true;
				}
			} finally {
				lock.unlock();
			}
			if (schedule) {
				scheduleWorker();
			}
		}

		private Delivery pollDelivery() {
			lock.lock();
			try {
				while (queue.isEmpty()) {
					if (closedSubscriber) {
						workerScheduled = false;
						return null;
					}
					try {
						notEmpty.await();
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
						workerScheduled = false;
						return null;
					}
				}
				if (closedSubscriber) {
					queue.clear();
					workerScheduled = false;
					return null;
				}
				Envelope first = queue.peekFirst();
				if (first.type() == EnvelopeType.METRICS) {
					Envelope envelope = queue.pollFirst();
					return Delivery.metrics((MetricsSnapshot) envelope.payload());
				}
				int batchLimit = subscription.maxBatchSize();
				long delayMillis = subscription.maxBatchDelayMillis();
				if (delayMillis > 0 && queue.size() < batchLimit) {
					long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(delayMillis);
					while (!closedSubscriber && queue.size() < batchLimit) {
						long remaining = deadline - System.nanoTime();
						if (remaining <= 0) {
							break;
						}
						try {
							notEmpty.awaitNanos(remaining);
						} catch (InterruptedException e) {
							Thread.currentThread().interrupt();
							break;
						}
					}
				}
				List<AuditRecord> batch = new ArrayList<>(Math.min(batchLimit, queue.size()));
				while (!queue.isEmpty() && batch.size() < batchLimit) {
					Envelope next = queue.peekFirst();
					if (next.type() != EnvelopeType.AUDIT) {
						break;
					}
					queue.pollFirst();
					batch.add((AuditRecord) next.payload());
				}
				if (batch.isEmpty()) {
					return null;
				}
				return Delivery.audit(batch);
			} finally {
				lock.unlock();
			}
		}

		private void deliver(Delivery delivery) {
			TelemetryExporter target = exporter;
			if (target == null || closedSubscriber || quarantined) {
				return;
			}
			long start = System.nanoTime();
			try {
				if (delivery.audit()) {
					target.onAudit(delivery.auditBatch());
				} else {
					target.onMetrics(delivery.metrics());
				}
				consecutiveFailures = 0;
			} catch (Throwable t) {
				failures.incrementAndGet();
				consecutiveFailures++;
				log.log(System.Logger.Level.WARNING, "Exportador de telemetria '" + pluginId
						+ "' lançou exceção durante entrega", t);
				if (consecutiveFailures >= QUARANTINE_FAILURE_THRESHOLD) {
					quarantined = true;
					int discarded;
					lock.lock();
					try {
						discarded = queue.size();
						queue.clear();
					} finally {
						lock.unlock();
					}
					dropped.addAndGet(discarded);
					log.log(System.Logger.Level.WARNING, "Exportador de telemetria '" + pluginId
							+ "' colocado em quarentena após " + QUARANTINE_FAILURE_THRESHOLD + " falhas");
				}
			} finally {
				lastLatencyMillis.set(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
			}
		}

		private void shutdown(long timeoutNanos) {
			TelemetryExporter target;
			int discarded;
			lock.lock();
			try {
				if (closedSubscriber) {
					return;
				}
				closedSubscriber = true;
				discarded = queue.size();
				queue.clear();
				notEmpty.signalAll();
				target = exporter;
				exporter = null;
			} finally {
				lock.unlock();
			}
			dropped.addAndGet(discarded);
			if (target == null || timeoutNanos <= 0) {
				return;
			}
			long deadline = System.nanoTime() + timeoutNanos;
			Thread worker = workerThread;
			if (worker != null && worker != Thread.currentThread()) {
				long waitNanos = deadline - System.nanoTime();
				if (waitNanos > 0) {
					try {
						long waitMillis = TimeUnit.NANOSECONDS.toMillis(waitNanos);
						int waitRemainder = (int) (waitNanos - TimeUnit.MILLISECONDS.toNanos(waitMillis));
						worker.join(waitMillis, waitRemainder);
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
					}
				}
			}
			Thread closer = Thread.ofVirtual().name("telemetry-close-" + pluginId).start(() -> {
				try {
					target.flush();
				} catch (Throwable t) {
					log.log(System.Logger.Level.WARNING,
							"Falha em flush() do exportador de telemetria '" + pluginId + "'", t);
				}
				try {
					target.close();
				} catch (Throwable t) {
					log.log(System.Logger.Level.WARNING,
							"Falha em close() do exportador de telemetria '" + pluginId + "'", t);
				}
			});
			long remainingNanos = deadline - System.nanoTime();
			if (remainingNanos > 0) {
				try {
					long millis = TimeUnit.NANOSECONDS.toMillis(remainingNanos);
					int nanos = (int) (remainingNanos - TimeUnit.MILLISECONDS.toNanos(millis));
					closer.join(millis, nanos);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
		}
	}

	private final class Port implements TelemetryPort {
		private final String pluginId;
		private final String sessionId;
		private final boolean pluginActor;

		private Port(String pluginId, String sessionId, boolean pluginActor) {
			this.pluginId = pluginId;
			this.sessionId = sessionId;
			this.pluginActor = pluginActor;
		}

		@Override
		public void audit(AuditRecord record) {
			try {
				if (record == null || closed.get()) {
					return;
				}
				long timestamp = record.timestampEpochMs() > 0 ? record.timestampEpochMs() : clock.millis();
				String actorType = pluginActor ? "plugin" : record.actorType();
				String actorId = pluginActor
						? (pluginId.isBlank() ? "unknown" : pluginId)
						: (record.actorId() == null ? "host" : record.actorId());
				String session = pluginActor
						? (sessionId.isBlank() ? "unknown" : sessionId)
						: (record.sessionId() == null || record.sessionId().isBlank() ? sessionId
								: record.sessionId());
				String correlation = record.correlationId() == null || record.correlationId().isBlank()
						? UUID.randomUUID().toString()
						: record.correlationId();
				String appVersion = record.appVersion() == null || record.appVersion().isBlank()
						? AppInfo.VERSION
						: record.appVersion();
				AuditRecord normalized = new AuditRecord(timestamp, session, actorType, actorId, record.category(),
						record.action(), record.targetType(), record.targetId(), record.outcome(),
						record.severity(), correlation, appVersion, record.message(), record.metadata(),
						record.schemaVersion());
				publishAudit(normalized);
			} catch (Throwable t) {
				dropped.incrementAndGet();
			}
		}

		@Override
		public Counter counter(String name, Map<String, String> tags) {
			try {
				return TelemetryHub.this.counter(pluginActor ? pluginId : null, name, tags);
			} catch (Throwable t) {
				return Counter.noop();
			}
		}

		@Override
		public Gauge gauge(String name, Supplier<Number> supplier, Map<String, String> tags) {
			try {
				return TelemetryHub.this.gauge(pluginActor ? pluginId : null, name, supplier, tags);
			} catch (Throwable t) {
				return Gauge.noop();
			}
		}

		@Override
		public Timer timer(String name, Map<String, String> tags) {
			try {
				return TelemetryHub.this.timer(pluginActor ? pluginId : null, name, tags);
			} catch (Throwable t) {
				return Timer.noop();
			}
		}
	}
}
