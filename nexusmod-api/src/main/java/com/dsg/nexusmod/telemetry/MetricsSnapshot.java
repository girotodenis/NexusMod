package com.dsg.nexusmod.telemetry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Snapshot imutável de métricas do host, produzido periodicamente pelo
 * coletor e distribuído por push aos exportadores inscritos em
 * {@link TelemetryKind#METRICS}.
 *
 * @param timestampEpochMs instante da coleta em epoch millis
 * @param sequence         número sequencial do snapshot
 * @param jvm              métricas da JVM
 * @param process          métricas do processo/SO
 * @param plugins          métricas dos plugins carregados
 * @param counters         contadores registrados por plugins/host
 * @param timers           estatísticas de medidores de duração
 * @param gauges           valores correntes de gauges
 */
public record MetricsSnapshot(
		long timestampEpochMs,
		long sequence,
		JvmMetrics jvm,
		ProcessMetrics process,
		List<PluginMetrics> plugins,
		Map<String, Double> counters,
		Map<String, TimerStats> timers,
		Map<String, Double> gauges) {

	/**
	 * Copia as coleções para visões imutáveis e normaliza nulos.
	 */
	public MetricsSnapshot {
		if (timestampEpochMs < 0) {
			throw new IllegalArgumentException("timestampEpochMs não pode ser negativo");
		}
		if (sequence < 0) {
			throw new IllegalArgumentException("sequence não pode ser negativo");
		}
		jvm = jvm == null ? JvmMetrics.empty() : jvm;
		process = process == null ? ProcessMetrics.empty() : process;
		plugins = plugins == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(plugins));
		counters = immutableMap(counters, value -> Double.isFinite(value) ? Math.max(0, value) : 0);
		timers = immutableMap(timers, value -> value == null ? new TimerStats(0, 0, 0) : value);
		gauges = immutableMap(gauges, value -> Double.isFinite(value) ? value : 0);
	}

	/**
	 * Cria um snapshot vazio com timestamp e sequência informados.
	 *
	 * @param timestampEpochMs instante da coleta
	 * @param sequence         número sequencial
	 * @return snapshot vazio
	 */
	public static MetricsSnapshot empty(long timestampEpochMs, long sequence) {
		return new MetricsSnapshot(timestampEpochMs, sequence, JvmMetrics.empty(), ProcessMetrics.empty(),
				List.of(), Map.of(), Map.of(), Map.of());
	}

	private static <T> Map<String, T> immutableMap(Map<String, T> source,
			java.util.function.UnaryOperator<T> sanitizer) {
		if (source == null || source.isEmpty()) {
			return Map.of();
		}
		Map<String, T> copy = new LinkedHashMap<>();
		source.forEach((key, value) -> {
			if (key != null) {
				copy.put(key, sanitizer.apply(value));
			}
		});
		return Collections.unmodifiableMap(copy);
	}
}
