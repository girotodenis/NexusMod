package com.dsg.nexusmod.demo.auditoria;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.telemetry.AuditRecord;
import com.dsg.nexusmod.telemetry.Outcome;
import com.dsg.nexusmod.telemetry.Severity;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnHide;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

public final class AuditoriaTelaController implements ControllerContent<JPanel> {

	private final DemoAuditoriaAmbiente ambiente;
	private final JPanel panel = new JPanel(new BorderLayout(8, 8));
	private final DefaultTableModel modelo = new DefaultTableModel(
			new Object[] { "Hora", "Ator", "Categoria", "Ação", "Desfecho", "Severidade", "Mensagem", "Metadados" }, 0) {
		@Override
		public boolean isCellEditable(int row, int column) {
			return false;
		}
	};
	private final JTable tabela = new JTable(modelo);
	private final JLabel status = new JLabel("Aguardando registros de auditoria...");
	private final SimpleDateFormat hora = new SimpleDateFormat("HH:mm:ss.SSS");
	private long ultimoTotal = -1;
	private Timer timer;

	public AuditoriaTelaController(DemoAuditoriaAmbiente ambiente) {
		this.ambiente = ambiente;
		panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

		JButton sucesso = new JButton("Emitir SUCCESS");
		sucesso.addActionListener(e -> {
			ambiente.emitirAuditoria("EVENTO_MANUAL", Outcome.SUCCESS, Severity.INFO,
					"Evento de auditoria emitido pela tela", false);
			atualizar();
		});
		JButton falha = new JButton("Emitir FAILURE (WARN)");
		falha.addActionListener(e -> {
			ambiente.emitirAuditoria("FALHA_SIMULADA", Outcome.FAILURE, Severity.WARN,
					"Falha simulada para demonstrar severidade", false);
			atualizar();
		});
		JButton negado = new JButton("Emitir DENIED com dados sensíveis");
		negado.addActionListener(e -> {
			ambiente.emitirAuditoria("ACESSO_NEGADO", Outcome.DENIED, Severity.WARN,
					"Metadados sensíveis devem chegar redigidos do hub", true);
			atualizar();
		});
		JPanel botoes = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
		botoes.add(sucesso);
		botoes.add(falha);
		botoes.add(negado);

		JPanel topo = new JPanel(new BorderLayout(0, 8));
		topo.add(new JLabel("Recebe auditoria filtrada do hub, grava em JSON Lines e produz eventos próprios."),
				BorderLayout.NORTH);
		topo.add(botoes, BorderLayout.SOUTH);

		panel.add(topo, BorderLayout.NORTH);
		panel.add(new JScrollPane(tabela), BorderLayout.CENTER);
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
		long total = ambiente.registrosRecebidos();
		if (total == ultimoTotal) {
			return;
		}
		ultimoTotal = total;
		List<AuditRecord> registros = ambiente.registros();
		modelo.setRowCount(0);
		for (int i = registros.size() - 1; i >= 0; i--) {
			AuditRecord record = registros.get(i);
			modelo.addRow(new Object[] {
					hora.format(new Date(record.timestampEpochMs())),
					record.actorType() + ":" + record.actorId(),
					record.category(),
					record.action(),
					record.outcome(),
					record.severity(),
					record.message(),
					record.metadata().toJavaObject() });
		}
		atualizarStatus();
	}

	private void atualizarStatus() {
		status.setText("Recebidos: " + ambiente.registrosRecebidos()
				+ " | Lotes: " + ambiente.lotesRecebidos()
				+ " | Falhas de gravação: " + ambiente.falhasGravacao()
				+ " | Arquivo: " + ambiente.arquivoAuditoria());
	}
}
