package com.dsg.nexusmod.mermar;

import java.awt.BorderLayout;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnHide;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

public class MermarTelaController implements ControllerContent<JPanel> {

	private static final Logger log = LoggerFactory.getLogger(MermarTelaController.class);

	private final JPanel panel = new JPanel(new BorderLayout());
	private final TabuleiroPanel tabuleiro = new TabuleiroPanel();
	private final SalaPanel salaPanel;

	public MermarTelaController() {
		this(new MermarEstadoJogo(Catalogo.carregar()));
	}

	MermarTelaController(MermarEstadoJogo estado) {
		salaPanel = new SalaPanel(estado.rede());
		panel.add(salaPanel, BorderLayout.WEST);
		panel.add(tabuleiro, BorderLayout.CENTER);
		JLabel status = new JLabel(
				"Mermar — protótipo do tabuleiro (mapa e catálogos placeholder; conteúdo pendente de conferência)");
		status.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
		panel.add(status, BorderLayout.SOUTH);
	}

	@Override
	public JPanel getPanel() {
		return panel;
	}

	TabuleiroPanel tabuleiro() {
		return tabuleiro;
	}

	SalaPanel salaPanel() {
		return salaPanel;
	}

	@OnInit
	public void onInit() {
		tabuleiro.iniciarAnimacao();
		salaPanel.iniciar();
		log.debug("Tela Mermar iniciada; animação do tabuleiro ativa e sala em rede ouvindo o barramento");
	}

	@OnHide
	public void onHide() {
		tabuleiro.pararAnimacao();
		log.debug("Tela Mermar oculta; animação do tabuleiro parada");
	}

	@OnDispose
	public void onDispose() {
		tabuleiro.pararAnimacao();
		tabuleiro.liberarRecursos();
		salaPanel.parar();
		log.debug("Tela Mermar descartada; recursos do tabuleiro e da sala liberados");
	}
}
