package com.dsg.nexusmod.demo.telemetria;

import org.pf4j.Extension;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.telemetry.AuditRecord;
import com.dsg.nexusmod.telemetry.Outcome;
import com.dsg.nexusmod.telemetry.Severity;
import com.dsg.nexusmod.telemetry.TelemetryExporter;
import com.dsg.nexusmod.telemetry.TelemetryExporterProvider;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

@Extension
public class TelemetriaExportadorProvider implements TelemetryExporterProvider {

	@Inject
	private PluginServices services;

	private volatile ColetorTelemetria coletor;

	@OnInit
	void onInit() {
		garantirInicializado();
		emitirAuditoria("INICIAR", "Exportador de telemetria de demonstração iniciado");
	}

	@OnDispose
	void onDispose() {
		emitirAuditoria("ENCERRAR", "Exportador de telemetria de demonstração encerrado");
	}

	@Override
	public TelemetryExporter exporter() {
		garantirInicializado();
		return coletor;
	}

	private synchronized void garantirInicializado() {
		if (coletor == null) {
			coletor = new ColetorTelemetria(DemoTelemetriaAmbiente.obter(services));
		}
	}

	private void emitirAuditoria(String acao, String mensagem) {
		services.telemetry().audit(AuditRecord.of(System.currentTimeMillis(), "plugin",
				DemoTelemetriaAmbiente.PLUGIN_ID, DemoTelemetriaAmbiente.CATEGORIA_AUDITORIA, acao,
				Outcome.SUCCESS, Severity.INFO, mensagem));
	}
}
