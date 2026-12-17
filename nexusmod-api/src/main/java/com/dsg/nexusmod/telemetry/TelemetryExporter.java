package com.dsg.nexusmod.telemetry;

import java.util.List;

/**
 * Consumidor de sinais de telemetria registrado por um plugin exportador.
 *
 * <p>Os callbacks são invocados fora da thread produtora e nunca devem
 * bloquear. O host mede a latência, isola exceções e coloca o exportador em
 * quarentena após falhas consecutivas. A assinatura é lida no registro;
 * alterá-la exige recarregar o plugin.</p>
 */
public interface TelemetryExporter {

	/**
	 * Assinatura declarada pelo exportador.
	 *
	 * @return assinatura desejada; nunca {@code null}
	 */
	default TelemetrySubscription subscription() {
		return TelemetrySubscription.defaults();
	}

	/**
	 * Recebe um lote de registros de auditoria.
	 *
	 * @param batch lote imutável em ordem de produção
	 */
	default void onAudit(List<AuditRecord> batch) {
	}

	/**
	 * Recebe um snapshot de métricas.
	 *
	 * @param snapshot snapshot imutável
	 */
	default void onMetrics(MetricsSnapshot snapshot) {
	}

	/**
	 * Solicita o esvaziamento de buffers pendentes do exportador.
	 */
	default void flush() {
	}

	/**
	 * Encerra o exportador e libera recursos.
	 */
	default void close() {
	}
}
