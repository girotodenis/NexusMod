package com.dsg.nexusmod.mermar;

import java.awt.BorderLayout;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.rede.BarramentoRede;
import com.dsg.nexusmod.mermar.rede.ClientePartida;
import com.dsg.nexusmod.mermar.rede.Envelope;
import com.dsg.nexusmod.mermar.rede.TipoMensagem;
import com.dsg.nexusmod.ui.lifecycle.OnChange;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnHide;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

public class MermarTelaController implements ControllerContent<JPanel> {

	private static final Logger log = LoggerFactory.getLogger(MermarTelaController.class);
	private static final String STATUS_PADRAO = "Mermar — protótipo do tabuleiro (mapa e catálogos placeholder; conteúdo pendente de conferência)";
	private static final String STATUS_SEM_PARTIDA = "Sem partida iniciada — abra 'Sala de rede local' no menu Mermar para criar ou entrar em uma sala.";

	private final JPanel panel = new JPanel(new BorderLayout());
	private final TabuleiroPanel tabuleiro = new TabuleiroPanel();
	private final JLabel statusLabel = new JLabel(STATUS_SEM_PARTIDA);
	private final MermarEstadoJogo estado;
	private BarramentoRede.Ouvinte ouvintePartida;
	private boolean ouvindo;
	private UiHost host;

	public MermarTelaController() {
		this(new MermarEstadoJogo(Catalogo.carregar()));
	}

	MermarTelaController(MermarEstadoJogo estado) {
		this.estado = estado;
		panel.add(tabuleiro, BorderLayout.CENTER);
		statusLabel.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
		JPanel rodape = new JPanel(new BorderLayout());
		rodape.add(statusLabel, BorderLayout.CENTER);
		panel.add(rodape, BorderLayout.SOUTH);
	}

	@Override
	public JPanel getPanel() {
		return panel;
	}

	TabuleiroPanel tabuleiro() {
		return tabuleiro;
	}

	JLabel statusLabel() {
		return statusLabel;
	}

	@OnInit
	public void onInit(UiHost host) {
		this.host = host;
		estado.definirTelaJogoVisivel(true);
		tabuleiro.iniciarAnimacao();
		iniciarOuvinte();
		aplicarEstadoCache();
		abrirPainelAcoes();
		log.debug("Tela Mermar iniciada; animação do tabuleiro ativa e painel de ações aberto");
	}

	@OnChange
	public void onChange(UiHost host) {
		this.host = host;
		estado.definirTelaJogoVisivel(true);
		tabuleiro.iniciarAnimacao();
		iniciarOuvinte();
		aplicarEstadoCache();
		abrirPainelAcoes();
	}

	void atualizarVisaoPartida(JsonObject payload) {
		JsonObject visaoPublica = payload.getObject("visaoPublica").orElse(JsonObject.empty());
		ClientePartida cliente = estado.rede().cliente();
		String meuId = cliente == null || cliente.idJogador() == null ? "" : cliente.idJogador();
		tabuleiro.atualizarVisaoPublica(visaoPublica, meuId);
		statusLabel.setText(STATUS_PADRAO);
	}

	private void aplicarEstadoCache() {
		JsonObject partida = estado.ultimoEstadoPartida();
		if (partida != null) {
			atualizarVisaoPartida(partida);
		} else {
			tabuleiro.limparVisao();
			statusLabel.setText(STATUS_SEM_PARTIDA);
		}
	}

	private void abrirPainelAcoes() {
		if (host != null) {
			host.openSidePanel(MermarPaineis.ACOES);
		}
	}

	private void iniciarOuvinte() {
		if (ouvindo) {
			return;
		}
		if (ouvintePartida == null) {
			ouvintePartida = new BarramentoRede.Ouvinte() {
				@Override
				public void aoReceber(Envelope envelope) {
					if (envelope.tipo() == TipoMensagem.ESTADO_PARTIDA) {
						atualizarVisaoPartida(envelope.payload());
					}
				}
			};
		}
		estado.rede().barramento().adicionarOuvinte(ouvintePartida);
		ouvindo = true;
	}

	private void pararOuvinte() {
		if (!ouvindo || ouvintePartida == null) {
			return;
		}
		estado.rede().barramento().removerOuvinte(ouvintePartida);
		ouvindo = false;
	}

	@OnHide
	public void onHide() {
		estado.definirTelaJogoVisivel(false);
		tabuleiro.pararAnimacao();
		pararOuvinte();
		MermarPaineis.fecharSeVisiveis(host, estado);
		log.debug("Tela Mermar oculta; animação do tabuleiro parada");
	}

	@OnDispose
	public void onDispose() {
		estado.definirTelaJogoVisivel(false);
		pararOuvinte();
		tabuleiro.pararAnimacao();
		tabuleiro.liberarRecursos();
		MermarPaineis.fecharSeVisiveis(host, estado);
		log.debug("Tela Mermar descartada; recursos do tabuleiro liberados");
	}
}
