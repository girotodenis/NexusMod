package com.dsg.nexusmod.telemetry;

import org.pf4j.ExtensionPoint;

/**
 * Ponto de extensão PF4J que permite a um plugin fornecer um exportador de
 * telemetria ao host.
 *
 * @see TelemetryExporter
 */
public interface TelemetryExporterProvider extends ExtensionPoint {

	/**
	 * Cria ou devolve o exportador de telemetria do plugin.
	 *
	 * @return exportador; {@code null} é ignorado pelo host
	 */
	TelemetryExporter exporter();
}
