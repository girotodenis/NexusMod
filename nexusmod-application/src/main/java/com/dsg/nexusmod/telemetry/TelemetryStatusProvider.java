package com.dsg.nexusmod.telemetry;

/**
 * Porta de consulta do status atual do hub de telemetria, consumida pela UI de
 * observabilidade sem acoplamento à implementação do hub.
 */
@FunctionalInterface
public interface TelemetryStatusProvider {

	/**
	 * Retorna o status atual do hub.
	 *
	 * @return status; nunca {@code null}
	 */
	TelemetryStatus status();

	/**
	 * Retorna um provedor neutro que sempre devolve status zerado.
	 *
	 * @return provedor vazio
	 */
	static TelemetryStatusProvider empty() {
		return TelemetryStatus::empty;
	}
}
