package com.dsg.nexusmod.telemetry;

/**
 * Snapshot de métricas da JVM.
 *
 * @param heapUsedBytes      heap em uso
 * @param heapMaxBytes       heap máximo (zero quando indefinido)
 * @param nonHeapUsedBytes   memória não-heap em uso
 * @param nonHeapMaxBytes    memória não-heap máxima (zero quando indefinida)
 * @param threadsActive      threads ativas
 * @param threadsPeak        pico de threads
 * @param classesLoaded      classes carregadas
 * @param classesLoadedTotal total de classes carregadas desde o início
 * @param uptimeMillis       uptime da JVM
 * @param gcCount            total de coletas de lixo
 * @param gcTimeMillis       tempo total de coletas de lixo
 */
public record JvmMetrics(
		long heapUsedBytes,
		long heapMaxBytes,
		long nonHeapUsedBytes,
		long nonHeapMaxBytes,
		int threadsActive,
		int threadsPeak,
		long classesLoaded,
		long classesLoadedTotal,
		long uptimeMillis,
		long gcCount,
		long gcTimeMillis) {

	/**
	 * Normaliza valores negativos para zero.
	 */
	public JvmMetrics {
		heapUsedBytes = nonNegative(heapUsedBytes);
		heapMaxBytes = nonNegative(heapMaxBytes);
		nonHeapUsedBytes = nonNegative(nonHeapUsedBytes);
		nonHeapMaxBytes = nonNegative(nonHeapMaxBytes);
		threadsActive = Math.max(0, threadsActive);
		threadsPeak = Math.max(0, threadsPeak);
		classesLoaded = nonNegative(classesLoaded);
		classesLoadedTotal = nonNegative(classesLoadedTotal);
		uptimeMillis = nonNegative(uptimeMillis);
		gcCount = nonNegative(gcCount);
		gcTimeMillis = nonNegative(gcTimeMillis);
	}

	/**
	 * Retorna um snapshot zerado.
	 *
	 * @return métricas JVM vazias
	 */
	public static JvmMetrics empty() {
		return new JvmMetrics(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
	}

	private static long nonNegative(long value) {
		return Math.max(0, value);
	}
}
