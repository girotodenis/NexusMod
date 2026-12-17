package com.dsg.nexusmod.demo.telemetria;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.Timer;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.telemetry.AuditRecord;
import com.dsg.nexusmod.telemetry.MetricsSnapshot;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnHide;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

public final class TelemetriaTelaController implements ControllerContent<JPanel> {

	private final DemoTelemetriaAmbiente ambiente;
	private final JPanel panel = new JPanel(new BorderLayout(8, 8));
	private final JTextArea area = new JTextArea(22, 90);
	private final JLabel status = new JLabel("Aguardando dados do hub...");
	private Timer timer;

	public TelemetriaTelaController(DemoTelemetriaAmbiente ambiente) {
		this.ambiente = ambiente;
		panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
		area.setEditable(false);
		area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

		JButton registrar = new JButton("Registrar operação (counter + audit)");
		registrar.addActionListener(e -> {
			ambiente.registrarOperacao();
			atualizar();
		});
		JButton cronometrar = new JButton("Simular trabalho (timer)");
		cronometrar.addActionListener(e -> {
			ambiente.simularTrabalho();
			atualizar();
		});
		JButton auditoria = new JButton("Emitir auditoria (WARN)");
		auditoria.addActionListener(e -> {
			ambiente.emitirAuditoriaManual();
			atualizar();
		});
		JPanel botoes = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
		botoes.add(registrar);
		botoes.add(cronometrar);
		botoes.add(auditoria);

		JPanel topo = new JPanel(new BorderLayout(0, 8));
		topo.add(new JLabel("Consome métricas/auditoria do hub e produz contador, timer, gauge e auditoria."),
				BorderLayout.NORTH);
		topo.add(botoes, BorderLayout.SOUTH);

		panel.add(topo, BorderLayout.NORTH);
		panel.add(new JScrollPane(area), BorderLayout.CENTER);
		panel.add(status, BorderLayout.SOUTH);
		atualizar();
	}

	@Override
	public JPanel getPanel() {
		return panel;
	}

	@OnInit
	public void onInit() {
		pararTimer();
		timer = new Timer(1000, e -> atualizar());
		timer.start();
		atualizar();
	}

	@OnHide
	public void onHide() {
		pararTimer();
	}

	@OnDispose
	public void onDispose() {
		pararTimer();
	}

	private void pararTimer() {
		if (timer != null) {
			timer.stop();
			timer = null;
		}
	}

	private void atualizar() {
		StringBuilder sb = new StringBuilder();
		sb.append("Arquivo de exportação: ").append(ambiente.arquivoExportacao()).append('\n');
		sb.append("Snapshots recebidos: ").append(ambiente.snapshotsRecebidos())
				.append(" | Lotes de auditoria: ").append(ambiente.lotesAuditoriaRecebidos())
				.append(" | Registros de auditoria: ").append(ambiente.registrosAuditoriaRecebidos())
				.append(" | Falhas de exportação: ").append(ambiente.falhasExportacao()).append('\n');

		MetricsSnapshot snapshot = ambiente.ultimoSnapshot();
		if (snapshot != null) {
			sb.append("\nÚltimo snapshot #").append(snapshot.sequence()).append(" em ")
					.append(Instant.ofEpochMilli(snapshot.timestampEpochMs())).append('\n');
			sb.append("  JVM: heap ").append(mb(snapshot.jvm().heapUsedBytes())).append(" / ")
					.append(mb(snapshot.jvm().heapMaxBytes())).append(" MB, threads ")
					.append(snapshot.jvm().threadsActive()).append(", uptime ")
					.append(snapshot.jvm().uptimeMillis() / 1000).append("s\n");
			sb.append("  Processo: cpu ").append(num(snapshot.process().processCpuLoad()))
					.append(", load ").append(num(snapshot.process().systemLoadAverage()))
					.append(", db ").append(snapshot.process().appDbSizeBytes()).append(" bytes\n");
			sb.append("  Plugins (").append(snapshot.plugins().size()).append("):\n");
			snapshot.plugins().forEach(p -> sb.append("    ").append(p.pluginId()).append(" v").append(p.version())
					.append(" estado=").append(p.state()).append(" extensoes=").append(p.extensions()).append('\n'));
			sb.append("  Contadores (").append(snapshot.counters().size()).append("):\n");
			snapshot.counters().forEach((k, v) -> sb.append("    ").append(k).append(" = ").append(num(v))
					.append('\n'));
			sb.append("  Timers (").append(snapshot.timers().size()).append("):\n");
			snapshot.timers().forEach((k, v) -> sb.append("    ").append(k).append(" = count=").append(v.count())
					.append(" totalMs=").append(num(v.totalMillis())).append(" maxMs=").append(num(v.maxMillis()))
					.append('\n'));
			sb.append("  Gauges (").append(snapshot.gauges().size()).append("):\n");
			snapshot.gauges().forEach(
					(k, v) -> sb.append("    ").append(k).append(" = ").append(num(v)).append('\n'));
		} else {
			sb.append("\nNenhum snapshot recebido ainda (o host publica a cada 30s por padrão;\n")
					.append("ajuste telemetry.metrics.intervalSeconds em Configurações → Telemetria).\n");
		}

		List<AuditRecord> recentes = ambiente.auditoriaRecebida();
		sb.append("\nAuditoria recebida (").append(recentes.size()).append(" em memória):\n");
		int inicio = Math.max(0, recentes.size() - 15);
		for (int i = inicio; i < recentes.size(); i++) {
			AuditRecord r = recentes.get(i);
			sb.append("  ").append(Instant.ofEpochMilli(r.timestampEpochMs())).append(" [").append(r.severity())
					.append("] ").append(r.actorId()).append(" ").append(r.category()).append('/')
					.append(r.action()).append(" ").append(r.outcome()).append(" - ").append(r.message())
					.append(" meta=").append(r.metadata().toJavaObject()).append('\n');
		}
		area.setText(sb.toString());
		status.setText("Atualizado em " + Instant.now());
	}

	private static String mb(long bytes) {
		return num(bytes / (1024.0 * 1024.0));
	}

	private static String num(double value) {
		return String.format(Locale.ROOT, "%.2f", value);
	}
}
