package com.dsg.nexusmod.telemetry;

/**
 * Porta de coleta de um snapshot de métricas. A implementação concreta vive na
 * camada de infraestrutura; o hub/serviço apenas agenda a coleta quando há
 * assinante interessado.
 */
public interface TelemetryMetricsSource {

	/**
	 * Monta um snapshot de métricas conforme a configuração informada.
	 *
	 * @param sequence número sequencial do snapshot
	 * @param config   configuração efetiva (fontes habilitadas etc.)
	 * @return snapshot de métricas; nunca {@code null}
	 */
	MetricsSnapshot collect(long sequence, TelemetryConfig config);
}
