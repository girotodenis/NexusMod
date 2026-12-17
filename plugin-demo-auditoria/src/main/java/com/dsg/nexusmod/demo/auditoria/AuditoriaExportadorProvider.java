package com.dsg.nexusmod.demo.auditoria;

import org.pf4j.Extension;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.telemetry.Outcome;
import com.dsg.nexusmod.telemetry.Severity;
import com.dsg.nexusmod.telemetry.TelemetryExporter;
import com.dsg.nexusmod.telemetry.TelemetryExporterProvider;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

@Extension
public class AuditoriaExportadorProvider implements TelemetryExporterProvider {

	@Inject
	private PluginServices services;

	private volatile DemoAuditoriaExportador exportador;

	@OnInit
	void onInit() {
		garantirInicializado();
		DemoAuditoriaAmbiente.obter(services).emitirAuditoria("INICIAR", Outcome.SUCCESS, Severity.INFO,
				"Plugin de auditoria de demonstração iniciado", false);
	}

	@OnDispose
	void onDispose() {
		DemoAuditoriaAmbiente.obter(services).emitirAuditoria("ENCERRAR", Outcome.SUCCESS, Severity.INFO,
				"Plugin de auditoria de demonstração encerrado", false);
	}

	@Override
	public TelemetryExporter exporter() {
		garantirInicializado();
		return exportador;
	}

	private synchronized void garantirInicializado() {
		if (exportador == null) {
			exportador = new DemoAuditoriaExportador(DemoAuditoriaAmbiente.obter(services));
		}
	}
}
