package com.dsg.nexusmod.telemetry;

/**
 * Snapshot de status do hub de telemetria para consulta pela UI.
 *
 * @param activeExporters      exportadores registrados e ativos
 * @param quarantinedExporters exportadores em quarentena por falhas
 * @param publishedAudit       registros de auditoria aceitos pelo hub
 * @param publishedMetrics     snapshots de métricas publicados
 * @param dropped              sinais descartados (quota, fila cheia, filtro)
 * @param failures             falhas em callbacks de exportadores
 * @param lastDeliveryLatencyMillis latência da última entrega em milissegundos
 */
public record TelemetryStatus(
		int activeExporters,
		int quarantinedExporters,
		long publishedAudit,
		long publishedMetrics,
		long dropped,
		long failures,
		long lastDeliveryLatencyMillis) {

	/**
	 * Retorna um status zerado.
	 *
	 * @return status sem atividade
	 */
	public static TelemetryStatus empty() {
		return new TelemetryStatus(0, 0, 0, 0, 0, 0, 0);
	}
}
