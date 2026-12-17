package com.dsg.nexusmod.demo.telemetria;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.osgi.PluginSession;
import com.dsg.nexusmod.telemetry.AuditRecord;
import com.dsg.nexusmod.telemetry.Counter;
import com.dsg.nexusmod.telemetry.Gauge;
import com.dsg.nexusmod.telemetry.MetricsSnapshot;
import com.dsg.nexusmod.telemetry.Outcome;
import com.dsg.nexusmod.telemetry.Severity;
import com.dsg.nexusmod.telemetry.TelemetryPort;
import com.dsg.nexusmod.telemetry.Timer;

final class DemoTelemetriaAmbiente {

	static final String PLUGIN_ID = "demo-telemetria";
	static final String CATEGORIA_AUDITORIA = "DEMO_TELEMETRIA";
	private static final String CHAVE_SESSAO = "demo-telemetria.ambiente";
	private static final int MAX_AUDITORIA_MEMORIA = 100;

	private final TelemetryPort telemetry;
	private final Counter operacoes;
	private final Timer trabalho;
	private final Gauge gaugeEventos;
	private final Path arquivoExportacao;
	private final List<AuditRecord> auditoriaRecebida = new CopyOnWriteArrayList<>();
	private final AtomicLong snapshotsRecebidos = new AtomicLong();
	private final AtomicLong lotesAuditoriaRecebidos = new AtomicLong();
	private final AtomicLong registrosAuditoriaRecebidos = new AtomicLong();
	private final AtomicLong falhasExportacao = new AtomicLong();
	private final AtomicLong totalRecebido = new AtomicLong();
	private volatile MetricsSnapshot ultimoSnapshot;

	private DemoTelemetriaAmbiente(PluginServices services) {
		this.telemetry = services.telemetry();
		this.operacoes = telemetry.counter("operacoes", Map.of("operation", "demo"));
		this.trabalho = telemetry.timer("trabalho", Map.of("operation", "simulacao"));
		this.gaugeEventos = telemetry.gauge("eventos.recebidos", () -> totalRecebido.get(),
				Map.of("result", "ok"));
		this.arquivoExportacao = services.environment().getAppHome().resolve("logs")
				.resolve("demo-telemetria-export.log");
	}

	static DemoTelemetriaAmbiente obter(PluginServices services) {
		PluginSession session = services.scope().session();
		synchronized (session) {
			return session.get(CHAVE_SESSAO, DemoTelemetriaAmbiente.class).orElseGet(() -> {
				DemoTelemetriaAmbiente ambiente = new DemoTelemetriaAmbiente(services);
				session.put(CHAVE_SESSAO, ambiente);
				return ambiente;
			});
		}
	}

	void registrarSnapshot(MetricsSnapshot snapshot) {
		snapshotsRecebidos.incrementAndGet();
		totalRecebido.incrementAndGet();
		ultimoSnapshot = snapshot;
	}

	void registrarLoteAuditoria(List<AuditRecord> lote) {
		lotesAuditoriaRecebidos.incrementAndGet();
		for (AuditRecord record : lote) {
			registrosAuditoriaRecebidos.incrementAndGet();
			totalRecebido.incrementAndGet();
			auditoriaRecebida.add(record);
		}
		while (auditoriaRecebida.size() > MAX_AUDITORIA_MEMORIA) {
			auditoriaRecebida.remove(0);
		}
	}

	void registrarFalhaExportacao() {
		falhasExportacao.incrementAndGet();
	}

	void registrarOperacao() {
		operacoes.increment();
		emitirAuditoria("OPERACAO", Severity.INFO, "Operação registrada pela tela de demonstração");
	}

	void simularTrabalho() {
		trabalho.record(() -> {
			try {
				Thread.sleep(25);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});
	}

	void emitirAuditoriaManual() {
		emitirAuditoria("EVENTO_MANUAL", Severity.WARN, "Registro de auditoria emitido manualmente");
	}

	private void emitirAuditoria(String acao, Severity severidade, String mensagem) {
		telemetry.audit(AuditRecord.of(System.currentTimeMillis(), "plugin", PLUGIN_ID, CATEGORIA_AUDITORIA,
				acao, Outcome.SUCCESS, severidade, mensagem));
	}

	Path arquivoExportacao() {
		return arquivoExportacao;
	}

	long snapshotsRecebidos() {
		return snapshotsRecebidos.get();
	}

	long lotesAuditoriaRecebidos() {
		return lotesAuditoriaRecebidos.get();
	}

	long registrosAuditoriaRecebidos() {
		return registrosAuditoriaRecebidos.get();
	}

	long falhasExportacao() {
		return falhasExportacao.get();
	}

	MetricsSnapshot ultimoSnapshot() {
		return ultimoSnapshot;
	}

	List<AuditRecord> auditoriaRecebida() {
		return List.copyOf(auditoriaRecebida);
	}

	Gauge gaugeEventos() {
		return gaugeEventos;
	}
}
