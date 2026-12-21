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
 * Controller do painel lateral flutuante de informações da partida (OVERLAY),
 * envolvendo o {@link InformacoesPanel} e reaplicando a última visão autorizada.
 */
final class MermarInformacoesController implements ControllerContent<JPanel> {

	private final MermarEstadoJogo estado;
	private final InformacoesPanel informacoesPanel;
	private final JPanel panel = new JPanel(new BorderLayout());
	private BarramentoRede.Ouvinte ouvinte;
	private boolean ouvindo;

	MermarInformacoesController() {
		this(new MermarEstadoJogo(Catalogo.carregar()));
	}

	MermarInformacoesController(MermarEstadoJogo estado) {
		this(estado, new InformacoesPanel());
	}

	MermarInformacoesController(MermarEstadoJogo estado, InformacoesPanel informacoesPanel) {
		this.estado = estado;
		this.informacoesPanel = informacoesPanel;
		JScrollPane rolagem = new JScrollPane(informacoesPanel);
		rolagem.setBorder(null);
		rolagem.getVerticalScrollBar().setUnitIncrement(16);
		panel.add(rolagem, BorderLayout.CENTER);
	}

	@Override
	public JPanel getPanel() {
		return panel;
	}

	InformacoesPanel informacoesPanel() {
		return informacoesPanel;
	}

	@OnInit
	public void onInit() {
		estado.definirPainelInformacoesVisivel(true);
		iniciarOuvinte();
		aplicarCache();
	}

	@OnChange
	public void onChange() {
		estado.definirPainelInformacoesVisivel(true);
		iniciarOuvinte();
		aplicarCache();
	}

	@OnHide
	public void onHide() {
		estado.definirPainelInformacoesVisivel(false);
		pararOuvinte();
	}

	@OnDispose
	public void onDispose() {
		estado.definirPainelInformacoesVisivel(false);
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
						aplicarVisao(envelope.payload());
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
		if (payload == null) {
			informacoesPanel.limpar();
			return;
		}
		aplicarVisao(payload);
	}

	private void aplicarVisao(JsonObject payload) {
		JsonObject visaoPublica = payload.getObject("visaoPublica").orElse(JsonObject.empty());
		JsonObject visaoPrivada = payload.getObject("visaoPrivada").orElse(JsonObject.empty());
		informacoesPanel.atualizar(visaoPublica, visaoPrivada, payload);
	}
}
