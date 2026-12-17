package com.dsg.nexusmod.telemetry;

/**
 * Snapshot de métricas do processo e do sistema operacional.
 *
 * @param systemLoadAverage  carga média do sistema (zero quando indisponível)
 * @param processCpuLoad     uso de CPU do processo entre 0 e 1 (zero quando indisponível)
 * @param freeMemoryBytes    memória livre para a JVM
 * @param totalMemoryBytes   memória total alocada à JVM
 * @param maxMemoryBytes     memória máxima da JVM (zero quando indefinida)
 * @param availableProcessors processadores disponíveis
 * @param appDbSizeBytes     tamanho de {@code db/app.db} (zero se ausente)
 * @param diskFreeBytes      espaço livre no diretório do app
 * @param diskTotalBytes     espaço total no diretório do app
 * @param pid                identificador do processo
 * @param startTimeEpochMs   instante de início do processo em epoch millis
 */
public record ProcessMetrics(
		double systemLoadAverage,
		double processCpuLoad,
		long freeMemoryBytes,
		long totalMemoryBytes,
		long maxMemoryBytes,
		int availableProcessors,
		long appDbSizeBytes,
		long diskFreeBytes,
		long diskTotalBytes,
		long pid,
		long startTimeEpochMs) {

	/**
	 * Normaliza valores negativos, não finitos e frações de CPU fora de 0..1.
	 */
	public ProcessMetrics {
		systemLoadAverage = nonNegative(systemLoadAverage);
		processCpuLoad = Double.isFinite(processCpuLoad) ? Math.max(0, Math.min(1, processCpuLoad)) : 0;
		freeMemoryBytes = Math.max(0, freeMemoryBytes);
		totalMemoryBytes = Math.max(0, totalMemoryBytes);
		maxMemoryBytes = Math.max(0, maxMemoryBytes);
		availableProcessors = Math.max(0, availableProcessors);
		appDbSizeBytes = Math.max(0, appDbSizeBytes);
		diskFreeBytes = Math.max(0, diskFreeBytes);
		diskTotalBytes = Math.max(0, diskTotalBytes);
		pid = Math.max(0, pid);
		startTimeEpochMs = Math.max(0, startTimeEpochMs);
	}

	/**
	 * Retorna um snapshot zerado.
	 *
	 * @return métricas de processo vazias
	 */
	public static ProcessMetrics empty() {
		return new ProcessMetrics(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
	}

	private static double nonNegative(double value) {
		return Double.isFinite(value) && value > 0 ? value : 0;
	}
}
