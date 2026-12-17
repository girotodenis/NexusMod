package com.dsg.nexusmod.telemetry;

/**
 * Espécie de sinal produzido pelo host: métricas agregadas (pull/snapshot)
 * ou registros de auditoria (push orientado a eventos).
 */
public enum TelemetryKind {
	METRICS,
	AUDIT
}
