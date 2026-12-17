package com.dsg.nexusmod.telemetry;

import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Assinatura declarada por um exportador de telemetria. Define quais sinais o
 * exportador deseja receber e os parâmetros de lote da entrega assíncrona.
 *
 * <p>Conjuntos vazios significam "todos" para espécies e categorias; filtro de
 * plugin nulo ou em branco significa todos. Valores de lote inválidos caem em
 * padrões seguros.</p>
 *
 * @param kinds              espécies de sinal assinadas
 * @param categories         allowlist de categorias de auditoria; vazio = todas
 * @param pluginFilter       filtro opcional por plugin
 * @param minSeverity        severidade mínima de auditoria
 * @param maxBatchSize       quantidade máxima de registros por lote
 * @param maxBatchDelayMillis atraso máximo para fechar um lote
 */
public record TelemetrySubscription(
		Set<TelemetryKind> kinds,
		Set<String> categories,
		String pluginFilter,
		Severity minSeverity,
		int maxBatchSize,
		long maxBatchDelayMillis) {

	/** Tamanho padrão de lote. */
	public static final int DEFAULT_MAX_BATCH_SIZE = 100;
	/** Atraso padrão de lote em milissegundos. */
	public static final long DEFAULT_MAX_BATCH_DELAY_MILLIS = 500;
	/** Limite superior defensivo do tamanho de lote. */
	public static final int MAX_BATCH_SIZE_LIMIT = 10_000;

	/**
	 * Normaliza e copia os campos da assinatura.
	 */
	public TelemetrySubscription {
		if (kinds == null || kinds.isEmpty()) {
			kinds = Collections.unmodifiableSet(EnumSet.allOf(TelemetryKind.class));
		} else {
			kinds = Collections.unmodifiableSet(EnumSet.copyOf(kinds));
		}
		if (categories == null || categories.isEmpty()) {
			categories = Set.of();
		} else {
			Set<String> copy = new LinkedHashSet<>();
			for (String category : categories) {
				if (category != null && !category.isBlank()) {
					copy.add(category.trim());
				}
			}
			categories = Collections.unmodifiableSet(copy);
		}
		pluginFilter = pluginFilter == null || pluginFilter.isBlank() ? null : pluginFilter.trim();
		minSeverity = minSeverity == null ? Severity.INFO : minSeverity;
		maxBatchSize = maxBatchSize <= 0 ? DEFAULT_MAX_BATCH_SIZE
				: Math.min(maxBatchSize, MAX_BATCH_SIZE_LIMIT);
		maxBatchDelayMillis = maxBatchDelayMillis < 0 ? 0
				: Math.min(maxBatchDelayMillis, 60_000L);
	}

	/**
	 * Assinatura padrão: todas as espécies e categorias, severidade mínima
	 * {@link Severity#INFO}, lote de até {@value #DEFAULT_MAX_BATCH_SIZE}
	 * registros e atraso de {@value #DEFAULT_MAX_BATCH_DELAY_MILLIS} ms.
	 *
	 * @return assinatura padrão
	 */
	public static TelemetrySubscription defaults() {
		return new TelemetrySubscription(Set.of(TelemetryKind.METRICS, TelemetryKind.AUDIT), Set.of(), null,
				Severity.INFO, DEFAULT_MAX_BATCH_SIZE, DEFAULT_MAX_BATCH_DELAY_MILLIS);
	}

	/**
	 * Informa se a espécie é assinada.
	 *
	 * @param kind espécie consultada
	 * @return {@code true} se assinada
	 */
	public boolean acceptsKind(TelemetryKind kind) {
		return kind != null && kinds.contains(kind);
	}

	/**
	 * Informa se o registro de auditoria passa nos filtros de espécie, categoria,
	 * plugin e severidade.
	 *
	 * @param record registro consultado
	 * @return {@code true} se deve ser entregue
	 */
	public boolean acceptsAudit(AuditRecord record) {
		if (record == null || !acceptsKind(TelemetryKind.AUDIT)) {
			return false;
		}
		if (!categories.isEmpty() && !categories.contains(record.category())) {
			return false;
		}
		if (pluginFilter != null && !pluginFilter.equals(record.actorId())
				&& !pluginFilter.equals(record.targetId())) {
			return false;
		}
		return record.severity().ordinal() >= minSeverity.ordinal();
	}

	/**
	 * Informa se o snapshot de métricas deve ser entregue.
	 *
	 * @param snapshot snapshot consultado
	 * @return {@code true} se assinado e compatível com o filtro de plugin
	 */
	public boolean acceptsMetrics(MetricsSnapshot snapshot) {
		if (snapshot == null || !acceptsKind(TelemetryKind.METRICS)) {
			return false;
		}
		if (pluginFilter == null) {
			return true;
		}
		for (PluginMetrics plugin : snapshot.plugins()) {
			if (pluginFilter.equals(plugin.pluginId())) {
				return true;
			}
		}
		return false;
	}
}
