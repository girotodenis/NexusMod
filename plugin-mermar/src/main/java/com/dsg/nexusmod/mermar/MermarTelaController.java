package com.dsg.nexusmod.mermar;

import java.awt.BorderLayout;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.json.JsonValue;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.dominio.Partida;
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
		tabuleiro.definirOuvinteMenuAcoes(new MenuAcoesFlutuante.Ouvinte() {
			@Override
			public void aoMover(MenuAcoesFlutuante.OpcaoMover destino) {
				executarMoverMenu(destino);
			}

			@Override
			public void aoRastrear() {
				executarRastrearMenu();
			}

			@Override
			public void aoPorto(String atividade) {
				executarPortoMenu(atividade);
			}

			@Override
			public void aoAtracar(String zona, String porto) {
				executarAtracarMenu(zona, porto);
			}

			@Override
			public void aoDesatracar(String zona) {
				executarDesatracarMenu(zona);
			}

			@Override
			public void aoPassar() {
				executarPassarMenu();
			}
		});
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
		if (meuId.isBlank()) {
			meuId = payload.getObject("visaoPrivada")
					.flatMap(privada -> privada.getString("jogador"))
					.orElse("");
		}
		tabuleiro.atualizarVisaoPublica(visaoPublica, meuId, extrairNomesJogadores(payload));
		statusLabel.setText(STATUS_PADRAO);
	}

	private Map<String, String> extrairNomesJogadores(JsonObject payload) {
		LinkedHashMap<String, String> nomes = new LinkedHashMap<>();
		lerParticipantes(estado.ultimoEstadoSala(), nomes);
		JsonObject sala = payload == null ? null : payload.getObject("sala").orElse(null);
		lerParticipantes(sala, nomes);
		ClientePartida cliente = estado.rede().cliente();
		if (cliente != null && cliente.idJogador() != null && !cliente.idJogador().isBlank()
				&& cliente.nome() != null && !cliente.nome().isBlank()) {
			nomes.putIfAbsent(cliente.idJogador(), cliente.nome());
		}
		return nomes;
	}

	private static void lerParticipantes(JsonObject sala, Map<String, String> nomes) {
		if (sala == null) {
			return;
		}
		for (JsonValue valor : sala.getArray("participantes").orElse(JsonArray.empty()).values()) {
			if (!(valor instanceof JsonObject participante)) {
				continue;
			}
			String id = participante.getString("id").orElse("");
			String nome = participante.getString("nome").orElse("");
			if (!id.isBlank() && !nome.isBlank()) {
				nomes.put(id, nome);
			}
		}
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

	private void executarMoverMenu(MenuAcoesFlutuante.OpcaoMover destino) {
		if (destino == null) {
			return;
		}
		AcoesPanel acoes = estado.acoesPanel();
		if (acoes != null) {
			acoes.acionarMoverMenu(destino.zona(), destino.porto());
			return;
		}
		JsonObject.Builder comando = JsonObject.builder()
				.put("acao", Partida.ACAO_MOVER)
				.put("zona", destino.zona());
		if (destino.porto() != null && !destino.porto().isBlank()) {
			comando.put("porto", destino.porto());
		}
		enviarComandoMenu(comando.build());
	}

	private void executarRastrearMenu() {
		AcoesPanel acoes = estado.acoesPanel();
		if (acoes != null) {
			acoes.acionarRastrearMenu();
			return;
		}
		enviarComandoMenu(JsonObject.builder().put("acao", Partida.ACAO_RASTREAR).build());
	}

	private void executarAtracarMenu(String zona, String porto) {
		if (zona == null || zona.isBlank() || porto == null || porto.isBlank()) {
			return;
		}
		AcoesPanel acoes = estado.acoesPanel();
		if (acoes != null) {
			acoes.acionarAtracarMenu(zona, porto);
			return;
		}
		enviarComandoMenu(JsonObject.builder()
				.put("acao", Partida.ACAO_MOVER)
				.put("zona", zona)
				.put("porto", porto)
				.build());
	}

	private void executarDesatracarMenu(String zona) {
		if (zona == null || zona.isBlank()) {
			return;
		}
		AcoesPanel acoes = estado.acoesPanel();
		if (acoes != null) {
			acoes.acionarDesatracarMenu(zona);
			return;
		}
		enviarComandoMenu(JsonObject.builder()
				.put("acao", Partida.ACAO_MOVER)
				.put("zona", zona)
				.build());
	}

	private void executarPassarMenu() {
		AcoesPanel acoes = estado.acoesPanel();
		if (acoes != null) {
			acoes.acionarPassarMenu();
			return;
		}
		enviarComandoMenu(JsonObject.builder().put("acao", Partida.ACAO_PASSAR).build());
	}

	private void executarPortoMenu(String atividade) {
		abrirModalAcaoPorto(atividade);
	}

	void abrirModalAcaoPorto(String atividade) {
		if (GraphicsEnvironment.isHeadless()) {
			log.debug("Modal de ação de porto não aberta em ambiente headless: {}", atividade);
			return;
		}
		Window owner = SwingUtilities.getWindowAncestor(panel);
		DialogoAcaoPorto dialogo = new DialogoAcaoPorto(owner, estado.catalogo(), estado, atividade);
		dialogo.setVisible(true);
	}

	private void enviarComandoMenu(JsonObject comando) {
		if (comando == null || !estado.rede().ativa()) {
			return;
		}
		Thread.ofVirtual().name("mermar-menu-acao").start(() -> {
			try {
				estado.rede().enviarComando(comando);
			} catch (Exception e) {
				log.debug("Falha ao enviar comando do menu flutuante", e);
			}
		});
	}

	@OnHide
	public void onHide() {
		estado.definirTelaJogoVisivel(false);
		tabuleiro.fecharMenuAcoes();
		tabuleiro.fecharMenuZona();
		tabuleiro.pararAnimacao();
		pararOuvinte();
		MermarPaineis.fecharSeVisiveis(host, estado);
		log.debug("Tela Mermar oculta; animação do tabuleiro parada");
	}

	@OnDispose
	public void onDispose() {
		estado.definirTelaJogoVisivel(false);
		tabuleiro.fecharMenuAcoes();
		tabuleiro.fecharMenuZona();
		pararOuvinte();
		tabuleiro.pararAnimacao();
		tabuleiro.liberarRecursos();
		MermarPaineis.fecharSeVisiveis(host, estado);
		log.debug("Tela Mermar descartada; recursos do tabuleiro liberados");
	}
}
