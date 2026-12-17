package com.dsg.nexusmod.demo.auditoria;

import java.util.List;
import java.util.Set;

import com.dsg.nexusmod.telemetry.AuditRecord;
import com.dsg.nexusmod.telemetry.Severity;
import com.dsg.nexusmod.telemetry.TelemetryExporter;
import com.dsg.nexusmod.telemetry.TelemetryKind;
import com.dsg.nexusmod.telemetry.TelemetrySubscription;

final class DemoAuditoriaExportador implements TelemetryExporter {

	private static final Set<String> CATEGORIAS = Set.of("PLUGIN", "PLUGIN_LIFECYCLE", "SETTINGS", "UPDATE", "APP",
			"DEMO_AUDITORIA", "DEMO_TELEMETRIA", "RENDA", "NEGOCIO");

	private final DemoAuditoriaAmbiente ambiente;

	DemoAuditoriaExportador(DemoAuditoriaAmbiente ambiente) {
		this.ambiente = ambiente;
	}

	@Override
	public TelemetrySubscription subscription() {
		return new TelemetrySubscription(Set.of(TelemetryKind.AUDIT), CATEGORIAS, null, Severity.INFO, 20, 300);
	}

	@Override
	public void onAudit(List<AuditRecord> batch) {
		if (batch == null || batch.isEmpty()) {
			return;
		}
		try {
			ambiente.registrarLote(batch);
		} catch (Throwable t) {
			ambiente.registrarFalhaGravacao();
		}
	}
}
