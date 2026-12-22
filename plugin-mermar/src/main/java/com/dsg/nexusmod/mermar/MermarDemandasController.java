package com.dsg.nexusmod.mermar;

import java.awt.BorderLayout;

import javax.swing.JPanel;
import javax.swing.JScrollPane;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.rede.BarramentoRede;
import com.dsg.nexusmod.mermar.rede.Envelope;
import com.dsg.nexusmod.mermar.rede.TipoMensagem;
import com.dsg.nexusmod.ui.lifecycle.OnChange;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnHide;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

/**
 * Controller da tela de menu "Demanda": hospeda o {@link DemandasPanel} e o
 * mantém sincronizado com a visão pública da partida em cache.
 */
final class MermarDemandasController implements ControllerContent<JPanel> {

	private final MermarEstadoJogo estado;
	private final DemandasPanel demandasPanel;
	private final JPanel panel = new JPanel(new BorderLayout());
	private BarramentoRede.Ouvinte ouvinte;
	private boolean ouvindo;

	MermarDemandasController() {
		this(new MermarEstadoJogo(Catalogo.carregar()));
	}

	MermarDemandasController(MermarEstadoJogo estado) {
		this(estado, new DemandasPanel(estado.catalogo()));
	}

	MermarDemandasController(MermarEstadoJogo estado, DemandasPanel demandasPanel) {
		this.estado = estado;
		this.demandasPanel = demandasPanel;
		JScrollPane rolagem = new JScrollPane(demandasPanel);
		rolagem.setBorder(null);
		rolagem.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		rolagem.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
		rolagem.getVerticalScrollBar().setUnitIncrement(16);
		panel.add(rolagem, BorderLayout.CENTER);
	}

	@Override
	public JPanel getPanel() {
		return panel;
	}

	DemandasPanel demandasPanel() {
		return demandasPanel;
	}

	@OnInit
	public void onInit() {
		iniciarOuvinte();
		aplicarCache();
	}

	@OnChange
	public void onChange() {
		iniciarOuvinte();
		aplicarCache();
	}

	@OnHide
	public void onHide() {
		pararOuvinte();
	}

	@OnDispose
	public void onDispose() {
		pararOuvinte();
	}

	private void iniciarOuvinte() {
		if (ouvindo) {
			return;
		}
		if (ouvinte == null) {
			ouvinte = new BarramentoRede.Ouvinte() {
				@Override
				public void aoReceber(Envelope envelope) {
					if (envelope.tipo() == TipoMensagem.ESTADO_PARTIDA) {
						demandasPanel.atualizar(envelope.payload());
					}
				}
			};
		}
		estado.rede().barramento().adicionarOuvinte(ouvinte);
		ouvindo = true;
	}

	private void pararOuvinte() {
		if (!ouvindo || ouvinte == null) {
			return;
		}
		estado.rede().barramento().removerOuvinte(ouvinte);
		ouvindo = false;
	}

	private void aplicarCache() {
		JsonObject payload = estado.ultimoEstadoPartida();
		demandasPanel.atualizar(payload);
	}
}
