package com.dsg.nexusmod.mermar;

import java.awt.BorderLayout;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.rede.BarramentoRede;
import com.dsg.nexusmod.mermar.rede.ClientePartida;
import com.dsg.nexusmod.mermar.rede.Envelope;
import com.dsg.nexusmod.mermar.rede.TipoMensagem;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnHide;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

public class MermarTelaController implements ControllerContent<JPanel> {

	private static final Logger log = LoggerFactory.getLogger(MermarTelaController.class);

	private final JPanel panel = new JPanel(new BorderLayout());
	private final TabuleiroPanel tabuleiro = new TabuleiroPanel();
	private final SalaPanel salaPanel;
	private final InformacoesPanel informacoesPanel = new InformacoesPanel();
	private final AcoesPanel acoesPanel;
	private final MermarEstadoJogo estado;
	private BarramentoRede.Ouvinte ouvintePartida;

	public MermarTelaController() {
		this(new MermarEstadoJogo(Catalogo.carregar()));
	}

	MermarTelaController(MermarEstadoJogo estado) {
		this.estado = estado;
		salaPanel = new SalaPanel(estado.rede());
		acoesPanel = new AcoesPanel(estado.rede(), estado.catalogo());
		panel.add(salaPanel, BorderLayout.WEST);
		panel.add(tabuleiro, BorderLayout.CENTER);
		panel.add(informacoesPanel, BorderLayout.EAST);
		JLabel status = new JLabel(
				"Mermar — protótipo do tabuleiro (mapa e catálogos placeholder; conteúdo pendente de conferência)");
		status.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
		JPanel rodape = new JPanel(new BorderLayout());
		rodape.add(acoesPanel, BorderLayout.CENTER);
		rodape.add(status, BorderLayout.SOUTH);
		panel.add(rodape, BorderLayout.SOUTH);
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

	InformacoesPanel informacoesPanel() {
		return informacoesPanel;
	}

	AcoesPanel acoesPanel() {
		return acoesPanel;
	}

	@OnInit
	public void onInit() {
		tabuleiro.iniciarAnimacao();
		salaPanel.iniciar();
		if (ouvintePartida == null) {
			ouvintePartida = new BarramentoRede.Ouvinte() {
				@Override
				public void aoReceber(Envelope envelope) {
					acoesPanel.aoReceber(envelope);
					if (envelope.tipo() == TipoMensagem.ESTADO_PARTIDA) {
						atualizarVisaoPartida(envelope.payload());
					}
				}
			};
			estado.rede().barramento().adicionarOuvinte(ouvintePartida);
		}
		log.debug("Tela Mermar iniciada; animação do tabuleiro ativa e sala em rede ouvindo o barramento");
	}

	void atualizarVisaoPartida(JsonObject payload) {
		JsonObject visaoPublica = payload.getObject("visaoPublica").orElse(JsonObject.empty());
		JsonObject visaoPrivada = payload.getObject("visaoPrivada").orElse(JsonObject.empty());
		ClientePartida cliente = estado.rede().cliente();
		String meuId = cliente == null || cliente.idJogador() == null ? "" : cliente.idJogador();
		tabuleiro.atualizarVisaoPublica(visaoPublica, meuId);
		informacoesPanel.atualizar(visaoPublica, visaoPrivada, payload);
		acoesPanel.atualizar(payload);
	}

	@OnHide
	public void onHide() {
		tabuleiro.pararAnimacao();
		log.debug("Tela Mermar oculta; animação do tabuleiro parada");
	}

	@OnDispose
	public void onDispose() {
		if (ouvintePartida != null) {
			estado.rede().barramento().removerOuvinte(ouvintePartida);
			ouvintePartida = null;
		}
		tabuleiro.pararAnimacao();
		tabuleiro.liberarRecursos();
		salaPanel.parar();
		log.debug("Tela Mermar descartada; recursos do tabuleiro e da sala liberados");
	}
}
