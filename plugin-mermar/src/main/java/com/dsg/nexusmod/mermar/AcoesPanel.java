package com.dsg.nexusmod.mermar;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonNumber;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.json.JsonString;
import com.dsg.nexusmod.json.JsonValue;
import com.dsg.nexusmod.mermar.dominio.AcaoPorto;
import com.dsg.nexusmod.mermar.dominio.Carta;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.dominio.DetalhesCarta;
import com.dsg.nexusmod.mermar.dominio.LocalImpacto;
import com.dsg.nexusmod.mermar.dominio.Partida;
import com.dsg.nexusmod.mermar.dominio.Preparacao;
import com.dsg.nexusmod.mermar.dominio.TipoCarta;
import com.dsg.nexusmod.mermar.dominio.TipoNavio;
import com.dsg.nexusmod.mermar.rede.BarramentoRede;
import com.dsg.nexusmod.mermar.rede.Envelope;
import com.dsg.nexusmod.mermar.rede.SessaoRede;
import com.dsg.nexusmod.mermar.rede.TipoMensagem;

/**
 * Painel de ações jogáveis: envia comandos autorizados ao servidor da sala e
 * exibe o retorno. Fluxos de turno, porto, decisões pendentes e saque ficam em
 * abas separadas para caber na janela principal sem ocultar o tabuleiro.
 */
final class AcoesPanel extends JPanel {

	private static final long serialVersionUID = 1L;

	@FunctionalInterface
	interface Enviador {
		void enviar(JsonObject comando) throws IOException;
	}

	private record Opcao(String id, String rotulo) {

		@Override
		public String toString() {
			return rotulo;
		}
	}

	private final transient Enviador enviador;
	private final transient SessaoRede sessao;
	private final Catalogo catalogo;
	private final Color corNormal;

	private final JLabel feedbackLabel = new JLabel("Ações de jogo aparecem aqui quando a partida começar.");
	private final JLabel turnoLabel = new JLabel("Aguardando início da partida.");
	private final JTabbedPane abas = new JTabbedPane();

	private final JComboBox<Opcao> zonaCombo = new JComboBox<>();
	private final JComboBox<Opcao> portoCombo = new JComboBox<>();
	private final JButton moverButton = new JButton("Mover");
	private final JComboBox<Opcao> alvoCombo = new JComboBox<>();
	private final JButton rastrearButton = new JButton("Rastrear");
	private final JButton investigarRumorMarButton = new JButton("Investigar rumor (mar)");
	private final JButton passarButton = new JButton("Passar");
	private final JButton declararButton = new JButton("Declarar vitória");
	private final JButton aposentarButton = new JButton("Aposentar");
	private final JComboBox<Opcao> gloriaCombo = new JComboBox<>();
	private final JButton usarGloriaButton = new JButton("Usar carta");
	private final JTextField ouroField = new JTextField("10", 4);
	private final JButton enterrarButton = new JButton("Enterrar ouro");

	private final JLabel decisaoStatusLabel = new JLabel("Nenhuma decisão pendente.");
	private final JTextArea decisaoDescricaoArea = new JTextArea(2, 40);
	private final JComboBox<Opcao> decisaoOpcoesCombo = new JComboBox<>();
	private final DefaultListModel<Opcao> decisaoDadosModel = new DefaultListModel<>();
	private final JList<Opcao> decisaoDadosList = new JList<>(decisaoDadosModel);
	private final JButton responderDecisaoButton = new JButton("Responder decisão");

	private final JLabel portoStatusLabel = new JLabel("Ação de porto não iniciada.");
	private final JButton abrirPortoButton = new JButton("Abrir ação de porto");
	private final JTabbedPane portoAbas = new JTabbedPane();
	private final DefaultListModel<Opcao> cargoModel = new DefaultListModel<>();
	private final JList<Opcao> cargoList = new JList<>(cargoModel);
	private final JButton venderButton = new JButton("Vender selecionadas");
	private final DefaultListModel<Opcao> ofertaModel = new DefaultListModel<>();
	private final JList<Opcao> ofertaList = new JList<>(ofertaModel);
	private final JButton consultarButton = new JButton("Consultar oferta");
	private final JButton comprarButton = new JButton("Comprar selecionadas");
	private final JComboBox<String> servicoCombo = new JComboBox<>(new String[] {
			AcaoPorto.SERVICO_COMPRAR_NAVIO, AcaoPorto.SERVICO_REPARAR,
			AcaoPorto.SERVICO_MODIFICACAO, AcaoPorto.SERVICO_ARMA_ESPECIAL });
	private final JComboBox<Opcao> navioCombo = new JComboBox<>();
	private final JComboBox<Opcao> localCombo = new JComboBox<>();
	private final JTextField pontosField = new JTextField(4);
	private final JComboBox<Opcao> armaCombo = new JComboBox<>();
	private final JComboBox<String> operacaoArmaCombo = new JComboBox<>(new String[] { "COMPRAR", "VENDER" });
	private final JButton estaleiroButton = new JButton("Executar estaleiro");
	private final JTextField tripulantesField = new JTextField(4);
	private final JButton recrutarButton = new JButton("Recrutar");
	private final JComboBox<Opcao> missaoCombo = new JComboBox<>();
	private final JComboBox<String> operacaoMissaoCombo = new JComboBox<>(new String[] { "REIVINDICAR", "CONCLUIR" });
	private final JButton missaoButton = new JButton("Executar missão");
	private final JButton rumorButton = new JButton("Obter rumor");
	private final JButton investigarRumorPortoButton = new JButton("Investigar rumor (porto)");
	private final JComboBox<Opcao> especialistaCombo = new JComboBox<>();
	private final JButton especialistaButton = new JButton("Contratar especialista");
	private final JTextField enterrarQtdField = new JTextField("10", 4);

	private final JTextArea saqueInfoArea = new JTextArea(3, 40);
	private final JButton saquearTudoButton = new JButton("Saquear tudo");
	private final JButton capturarNavioButton = new JButton("Capturar navio");
	private final JButton ignorarSaqueButton = new JButton("Ignorar saque");
	private final JTextField saqueOuroField = new JTextField("0", 5);
	private final DefaultListModel<Opcao> saqueCargasModel = new DefaultListModel<>();
	private final JList<Opcao> saqueCargasList = new JList<>(saqueCargasModel);
	private final DefaultListModel<Opcao> saqueCartasModel = new DefaultListModel<>();
	private final JList<Opcao> saqueCartasList = new JList<>(saqueCartasModel);
	private final DefaultListModel<Opcao> saqueArmasModel = new DefaultListModel<>();
	private final JList<Opcao> saqueArmasList = new JList<>(saqueArmasModel);
	private final DefaultListModel<Opcao> saqueEspecialistasModel = new DefaultListModel<>();
	private final JList<Opcao> saqueEspecialistasList = new JList<>(saqueEspecialistasModel);
	private final JCheckBox saqueRumorCheck = new JCheckBox("Rumor");
	private final JCheckBox saqueCapturarCheck = new JCheckBox("Capturar navio");
	private final JButton aplicarSelecaoSaqueButton = new JButton("Aplicar seleção");

	private final JLabel barcoStatusLabel = new JLabel("Aguardando estado da preparação.");
	private final JButton escolherEscunaButton = new JButton("Escolher Escuna");
	private final JButton escolherCaravelaButton = new JButton("Escolher Caravela");

	private JsonObject payload = JsonObject.empty();
	private JsonObject publica = JsonObject.empty();
	private JsonObject privada = JsonObject.empty();
	private String meuId = "";
	private boolean meuTurno;
	private boolean encerrada;
	private boolean portoAberto;
	private boolean decisaoMinha;
	private boolean saqueDisponivel;
	private boolean escolhaNavioPendente;
	private boolean preparacaoRevelada;
	private String ultimaZonaSelecionada = "";
	private boolean atualizando;

	AcoesPanel(SessaoRede sessao) {
		this(sessao, Catalogo.carregar());
	}

	AcoesPanel(SessaoRede sessao, Catalogo catalogo) {
		this(sessao == null ? null : comando -> sessao.enviarComando(comando), catalogo, sessao);
	}

	AcoesPanel(Enviador enviador) {
		this(enviador, Catalogo.carregar());
	}

	AcoesPanel(Enviador enviador, Catalogo catalogo) {
		this(enviador, catalogo, null);
	}

	private AcoesPanel(Enviador enviador, Catalogo catalogo, SessaoRede sessao) {
		this.enviador = enviador;
		this.sessao = sessao;
		this.catalogo = catalogo == null ? Catalogo.carregar() : catalogo;
		setLayout(new BorderLayout(4, 4));
		setBorder(BorderFactory.createEmptyBorder(4, 8, 6, 8));
		corNormal = feedbackLabel.getForeground();
		feedbackLabel.setBorder(BorderFactory.createEmptyBorder(0, 2, 2, 2));
		add(feedbackLabel, BorderLayout.NORTH);
		add(abas, BorderLayout.CENTER);
		zonaCombo.setName("zonaCombo");
		portoCombo.setName("portoCombo");
		alvoCombo.setName("alvoCombo");
		gloriaCombo.setName("gloriaCombo");
		decisaoOpcoesCombo.setName("decisaoOpcoesCombo");
		decisaoDadosList.setName("decisaoDadosList");
		armaCombo.setName("armaCombo");
		operacaoArmaCombo.setName("operacaoArmaCombo");
		servicoCombo.setName("servicoCombo");
		especialistaCombo.setName("especialistaCombo");
		cargoList.setName("cargoList");
		ofertaList.setName("ofertaList");
		missaoCombo.setName("missaoCombo");
		saqueOuroField.setName("saqueOuroField");
		saqueCargasList.setName("saqueCargasList");
		saqueCartasList.setName("saqueCartasList");
		saqueArmasList.setName("saqueArmasList");
		saqueEspecialistasList.setName("saqueEspecialistasList");
		saqueRumorCheck.setName("saqueRumorCheck");
		saqueCapturarCheck.setName("saqueCapturarCheck");

		abas.setTabLayoutPolicy(JTabbedPane.WRAP_TAB_LAYOUT);
		abas.addTab("Turno", rolagemAba(criarAbaTurno()));
		abas.addTab("Porto", rolagemAba(criarAbaPorto()));
		abas.addTab("Decisão", rolagemAba(criarAbaDecisao()));
		abas.addTab("Saque", rolagemAba(criarAbaSaque()));
		abas.addTab("Barco", rolagemAba(criarAbaBarco()));
		conectarEventos();
		atualizarArmas();
		habilitarControles();
	}

	private static JPanel novaLinha() {
		JPanel linha = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
		linha.setAlignmentX(Component.LEFT_ALIGNMENT);
		return linha;
	}

	private static JScrollPane rolagemAba(Component conteudo) {
		JScrollPane rolagem = new JScrollPane(conteudo);
		rolagem.setBorder(null);
		rolagem.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
		rolagem.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
		rolagem.getVerticalScrollBar().setUnitIncrement(16);
		return rolagem;
	}

	private JPanel criarAbaTurno() {
		JPanel painel = new JPanel();
		painel.setLayout(new BoxLayout(painel, BoxLayout.Y_AXIS));

		JPanel linha1 = novaLinha();
		linha1.add(new JLabel("Mover para zona:"));
		zonaCombo.setPreferredSize(new Dimension(64, 26));
		linha1.add(zonaCombo);
		linha1.add(new JLabel("porto:"));
		portoCombo.setPreferredSize(new Dimension(120, 26));
		linha1.add(portoCombo);
		linha1.add(moverButton);
		linha1.add(new JLabel("   Rastrear alvo:"));
		alvoCombo.setPreferredSize(new Dimension(160, 26));
		alvoCombo.setToolTipText("Alvos elegíveis na zona atual: jogador no mar, NPC ou ficha de mercador");
		linha1.add(alvoCombo);
		linha1.add(rastrearButton);
		linha1.add(investigarRumorMarButton);
		painel.add(linha1);

		JPanel linha0 = novaLinha();
		linha0.add(turnoLabel);
		painel.add(linha0);

		JPanel linha2 = novaLinha();
		linha2.add(passarButton);
		linha2.add(declararButton);
		linha2.add(aposentarButton);
		linha2.add(new JLabel("   Carta de glória:"));
		gloriaCombo.setPreferredSize(new Dimension(180, 26));
		linha2.add(gloriaCombo);
		linha2.add(usarGloriaButton);
		linha2.add(new JLabel("   Ouro a enterrar:"));
		linha2.add(ouroField);
		linha2.add(enterrarButton);
		painel.add(linha2);
		return painel;
	}

	private JPanel criarAbaDecisao() {
		JPanel painel = new JPanel();
		painel.setLayout(new BoxLayout(painel, BoxLayout.Y_AXIS));
		decisaoDescricaoArea.setEditable(false);
		decisaoDescricaoArea.setLineWrap(true);
		decisaoDescricaoArea.setWrapStyleWord(true);
		decisaoDescricaoArea.setOpaque(false);
		decisaoDescricaoArea.setBorder(null);
		JPanel linha = novaLinha();
		linha.add(decisaoStatusLabel);
		painel.add(linha);
		JPanel linha2 = novaLinha();
		JScrollPane rolagem = new JScrollPane(decisaoDescricaoArea);
		rolagem.setPreferredSize(new Dimension(260, 46));
		rolagem.setBorder(null);
		linha2.add(rolagem);
		linha2.add(new JLabel("Opção:"));
		decisaoOpcoesCombo.setPreferredSize(new Dimension(160, 26));
		linha2.add(decisaoOpcoesCombo);
		linha2.add(responderDecisaoButton);
		painel.add(linha2);
		JPanel linha3 = novaLinha();
		linha3.add(new JLabel("Dados a repetir (vazio = todos):"));
		decisaoDadosList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
		decisaoDadosList.setVisibleRowCount(2);
		JScrollPane rolagemDados = new JScrollPane(decisaoDadosList);
		rolagemDados.setPreferredSize(new Dimension(160, 44));
		linha3.add(rolagemDados);
		painel.add(linha3);
		return painel;
	}

	private JPanel criarAbaPorto() {
		JPanel painel = new JPanel(new BorderLayout(4, 2));
		JPanel topo = novaLinha();
		topo.add(portoStatusLabel);
		topo.add(abrirPortoButton);
		painel.add(topo, BorderLayout.NORTH);

		JPanel vender = novaLinha();
		cargoList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
		cargoList.setVisibleRowCount(3);
		JScrollPane rolagemCarga = new JScrollPane(cargoList);
		rolagemCarga.setPreferredSize(new Dimension(180, 58));
		vender.add(new JLabel("Carga:"));
		vender.add(rolagemCarga);
		vender.add(venderButton);
		portoAbas.addTab("Vender", vender);

		JPanel comprar = novaLinha();
		ofertaList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
		ofertaList.setVisibleRowCount(3);
		JScrollPane rolagemOferta = new JScrollPane(ofertaList);
		rolagemOferta.setPreferredSize(new Dimension(180, 58));
		comprar.add(new JLabel("Oferta:"));
		comprar.add(rolagemOferta);
		comprar.add(consultarButton);
		comprar.add(comprarButton);
		portoAbas.addTab("Comprar", comprar);

		JPanel estaleiro = new JPanel();
		estaleiro.setLayout(new BoxLayout(estaleiro, BoxLayout.Y_AXIS));
		JPanel linhaEst = novaLinha();
		linhaEst.add(new JLabel("Serviço:"));
		linhaEst.add(servicoCombo);
		linhaEst.add(new JLabel("Navio:"));
		navioCombo.setPreferredSize(new Dimension(90, 26));
		linhaEst.add(navioCombo);
		linhaEst.add(new JLabel("Local:"));
		localCombo.setPreferredSize(new Dimension(90, 26));
		linhaEst.add(localCombo);
		linhaEst.add(new JLabel("Pontos:"));
		linhaEst.add(pontosField);
		linhaEst.add(new JLabel("Arma:"));
		armaCombo.setPreferredSize(new Dimension(160, 26));
		linhaEst.add(armaCombo);
		linhaEst.add(operacaoArmaCombo);
		linhaEst.add(estaleiroButton);
		estaleiro.add(linhaEst);
		portoAbas.addTab("Estaleiro", estaleiro);

		JPanel tripulacao = new JPanel();
		tripulacao.setLayout(new BoxLayout(tripulacao, BoxLayout.Y_AXIS));
		JPanel linhaTrip = novaLinha();
		linhaTrip.add(new JLabel("Tripulantes a recrutar:"));
		linhaTrip.add(tripulantesField);
		linhaTrip.add(recrutarButton);
		linhaTrip.add(new JLabel("   Missão:"));
		missaoCombo.setPreferredSize(new Dimension(150, 26));
		linhaTrip.add(missaoCombo);
		linhaTrip.add(operacaoMissaoCombo);
		linhaTrip.add(missaoButton);
		tripulacao.add(linhaTrip);
		JPanel linhaRumor = novaLinha();
		linhaRumor.add(rumorButton);
		linhaRumor.add(investigarRumorPortoButton);
		tripulacao.add(linhaRumor);
		portoAbas.addTab("Tripulação/Missão/Rumor", tripulacao);

		portoAbas.addTab("Especialista/Ouro", combinacaoEspecialistaOuro());
		painel.add(portoAbas, BorderLayout.CENTER);
		return painel;
	}

	private JPanel combinacaoEspecialistaOuro() {
		JPanel painel = new JPanel();
		painel.setLayout(new BoxLayout(painel, BoxLayout.Y_AXIS));
		JPanel linha = novaLinha();
		linha.add(new JLabel("Especialista:"));
		especialistaCombo.setPreferredSize(new Dimension(180, 26));
		linha.add(especialistaCombo);
		linha.add(especialistaButton);
		painel.add(linha);
		JPanel ouro = novaLinha();
		ouro.add(new JLabel("Ouro a enterrar no porto de origem:"));
		ouro.add(enterrarQtdField);
		ouro.add(new JButton("Enterrar no porto"));
		((JButton) ouro.getComponent(ouro.getComponentCount() - 1)).addActionListener(evento -> enviarEnterroPorto());
		painel.add(ouro);
		return painel;
	}

	private JPanel criarAbaSaque() {
		JPanel painel = new JPanel();
		painel.setLayout(new BoxLayout(painel, BoxLayout.Y_AXIS));
		saqueInfoArea.setEditable(false);
		saqueInfoArea.setLineWrap(true);
		saqueInfoArea.setWrapStyleWord(true);
		saqueInfoArea.setOpaque(false);
		saqueInfoArea.setBorder(null);
		JPanel linha = novaLinha();
		JScrollPane rolagem = new JScrollPane(saqueInfoArea);
		rolagem.setPreferredSize(new Dimension(280, 58));
		rolagem.setBorder(null);
		linha.add(rolagem);
		linha.add(saquearTudoButton);
		linha.add(capturarNavioButton);
		linha.add(ignorarSaqueButton);
		painel.add(linha);
		painel.add(criarSelecaoSaque());
		return painel;
	}

	private JPanel criarSelecaoSaque() {
		JPanel painel = new JPanel();
		painel.setLayout(new BoxLayout(painel, BoxLayout.Y_AXIS));
		JPanel linhaOuro = novaLinha();
		linhaOuro.add(new JLabel("Ouro a saquear:"));
		linhaOuro.add(saqueOuroField);
		linhaOuro.add(saqueRumorCheck);
		linhaOuro.add(saqueCapturarCheck);
		linhaOuro.add(aplicarSelecaoSaqueButton);
		painel.add(linhaOuro);
		JPanel linhaListas = novaLinha();
		linhaListas.add(new JLabel("Cargas:"));
		linhaListas.add(criarListaSaque(saqueCargasList, new Dimension(110, 46)));
		linhaListas.add(new JLabel("Cartas:"));
		linhaListas.add(criarListaSaque(saqueCartasList, new Dimension(110, 46)));
		linhaListas.add(new JLabel("Armas:"));
		linhaListas.add(criarListaSaque(saqueArmasList, new Dimension(100, 46)));
		linhaListas.add(new JLabel("Especialistas:"));
		linhaListas.add(criarListaSaque(saqueEspecialistasList, new Dimension(110, 46)));
		painel.add(linhaListas);
		return painel;
	}

	private static JScrollPane criarListaSaque(JList<Opcao> lista, Dimension dimensao) {
		lista.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
		lista.setVisibleRowCount(2);
		JScrollPane rolagem = new JScrollPane(lista);
		rolagem.setPreferredSize(dimensao);
		return rolagem;
	}

	private JPanel criarAbaBarco() {
		JPanel painel = new JPanel();
		painel.setLayout(new BoxLayout(painel, BoxLayout.Y_AXIS));
		barcoStatusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
		barcoStatusLabel.setBorder(BorderFactory.createEmptyBorder(4, 2, 6, 2));
		painel.add(barcoStatusLabel);
		JPanel linha = novaLinha();
		linha.add(escolherEscunaButton);
		linha.add(escolherCaravelaButton);
		painel.add(linha);
		JLabel aviso = new JLabel("Escolha secreta da preparação (Escuna ou Caravela).");
		aviso.setAlignmentX(Component.LEFT_ALIGNMENT);
		aviso.setBorder(BorderFactory.createEmptyBorder(6, 2, 2, 2));
		painel.add(aviso);
		return painel;
	}

	private void conectarEventos() {
		zonaCombo.addActionListener(evento -> {
			if (!atualizando) {
				atualizarPortosDaZona(null);
			}
		});
		moverButton.addActionListener(evento -> enviarMovimento());
		rastrearButton.addActionListener(evento -> enviarRastreio(false));
		investigarRumorMarButton.addActionListener(evento -> enviarRastreio(true));
		passarButton.addActionListener(evento -> enviar(JsonObject.builder()
				.put("acao", Partida.ACAO_PASSAR).build(), "Passar turno"));
		declararButton.addActionListener(evento -> enviar(JsonObject.builder()
				.put("acao", Partida.ACAO_DECLARAR_VITORIA).build(), "Declarar vitória"));
		aposentarButton.addActionListener(evento -> enviar(JsonObject.builder()
				.put("acao", Partida.ACAO_APOSENTAR).build(), "Aposentar capitão"));
		usarGloriaButton.addActionListener(evento -> enviarUsoGloria());
		enterrarButton.addActionListener(evento -> enviarEnterro(ouroField, "Enterrar ouro"));
		responderDecisaoButton.addActionListener(evento -> enviarDecisao());
		abrirPortoButton.addActionListener(evento -> enviar(JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO).build(), "Abrir ação de porto"));
		venderButton.addActionListener(evento -> enviarVenda());
		consultarButton.addActionListener(evento -> enviar(JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", AcaoPorto.ATIVIDADE_COMPRAR).build(), "Consultar oferta"));
		comprarButton.addActionListener(evento -> enviarCompra());
		operacaoArmaCombo.addActionListener(evento -> {
			if (!atualizando) {
				atualizarArmas();
			}
		});
		estaleiroButton.addActionListener(evento -> enviarEstaleiro());
		recrutarButton.addActionListener(evento -> enviarRecrutamento());
		missaoButton.addActionListener(evento -> enviarMissao());
		rumorButton.addActionListener(evento -> enviarAtividadeRumor("OBTER"));
		investigarRumorPortoButton.addActionListener(evento -> enviarAtividadeRumor("INVESTIGAR"));
		especialistaButton.addActionListener(evento -> enviarEspecialista());
		saquearTudoButton.addActionListener(evento -> enviarSaque("TUDO"));
		capturarNavioButton.addActionListener(evento -> enviarSaque("CAPTURAR"));
		ignorarSaqueButton.addActionListener(evento -> enviarSaque("NENHUM"));
		aplicarSelecaoSaqueButton.addActionListener(evento -> enviarSelecaoSaque());
		escolherEscunaButton.addActionListener(evento -> enviarEscolhaNavio(TipoNavio.ESCUNA));
		escolherCaravelaButton.addActionListener(evento -> enviarEscolhaNavio(TipoNavio.CARAVELA));
		for (TipoNavio tipo : TipoNavio.values()) {
			if (tipo.podeComprar()) {
				navioCombo.addItem(new Opcao(tipo.name(), tipo.rotulo()));
			}
		}
		for (LocalImpacto local : LocalImpacto.values()) {
			if (local != LocalImpacto.TRIPULACAO) {
				localCombo.addItem(new Opcao(local.name(), local.name()));
			}
		}
	}

	void aoReceber(Envelope envelope) {
		if (envelope == null) {
			return;
		}
		if (envelope.tipo() == TipoMensagem.RESULTADO_COMANDO) {
			JsonObject payloadEnvelope = envelope.payload();
			boolean aplicado = payloadEnvelope.getBoolean("aplicado").orElse(false);
			boolean duplicado = payloadEnvelope.getBoolean("duplicado").orElse(false);
			String detalhe = payloadEnvelope.getObject("resultado")
					.flatMap(resultado -> resultado.getString("detalhe")).orElse("");
			if (duplicado) {
				mostrarFeedback("Comando já aplicado anteriormente (duplicado ignorado).", corNormal);
			} else if (aplicado) {
				mostrarFeedback(detalhe.isBlank() ? "Comando aplicado." : detalhe, corNormal);
			} else {
				mostrarFeedback("Comando não aplicado.", new Color(0xD9534F));
			}
		} else if (envelope.tipo() == TipoMensagem.ERRO) {
			String codigo = envelope.payload().getString("codigo").orElse("ERRO");
			String mensagem = envelope.payload().getString("mensagem").orElse("Falha no comando");
			mostrarFeedback(codigo + ": " + mensagem, new Color(0xD9534F));
		}
	}

	void atualizar(JsonObject payloadRecebido) {
		payload = payloadRecebido == null ? JsonObject.empty() : payloadRecebido;
		publica = payload.getObject("visaoPublica").orElse(JsonObject.empty());
		privada = payload.getObject("visaoPrivada").orElse(JsonObject.empty());
		meuId = privada.getString("jogador").orElse("");
		encerrada = "ENCERRADA".equals(publica.getString("estado").orElse(""));
		String jogadorAtivo = publica.getString("jogadorAtivo").orElse("");
		int acoesRestantes = publica.getNumber("acoesRestantes").map(BigDecimal::intValue).orElse(0);
		meuTurno = !encerrada && !meuId.isBlank() && meuId.equals(jogadorAtivo) && acoesRestantes > 0;
		int rodada = publica.getNumber("rodada").map(BigDecimal::intValue).orElse(0);
		turnoLabel.setText(encerrada ? "Partida encerrada."
				: "Rodada " + rodada + " | Jogador ativo: " + (jogadorAtivo.isBlank() ? "-" : jogadorAtivo)
						+ " | Ações restantes: " + acoesRestantes + (meuTurno ? " | SUA VEZ" : ""));
		if (feedbackLabel.getText().startsWith("Ações de jogo aparecem")) {
			if (encerrada) {
				mostrarFeedback("Partida encerrada.", corNormal);
			} else if (meuTurno) {
				mostrarFeedback("Sua vez: escolha uma ação ou abra as abas Porto/Decisão/Saque.", corNormal);
			} else {
				mostrarFeedback("Aguardando o jogador ativo.", corNormal);
			}
		}
		atualizando = true;
		try {
			atualizarMapa();
			atualizarRecursos();
			atualizarDecisao();
			atualizarPorto();
			atualizarSaque();
			atualizarBarco();
		} finally {
			atualizando = false;
		}
		habilitarControles();
	}

	private void atualizarBarco() {
		JsonObject preparacao = payload.getObject("preparacao").orElse(JsonObject.empty());
		JsonObject publicaPreparacao = preparacao.getObject("publica").orElse(JsonObject.empty());
		JsonObject privadaPreparacao = preparacao.getObject("privada").orElse(JsonObject.empty());
		preparacaoRevelada = publicaPreparacao.getBoolean("revelada").orElse(false);
		escolhaNavioPendente = !preparacaoRevelada
				&& privadaPreparacao.getObject("decisaoPendente").isPresent();
		if (preparacao.isEmpty()) {
			barcoStatusLabel.setText("Aguardando estado da preparação.");
			return;
		}
		if (preparacaoRevelada) {
			String navio = privadaPreparacao.getObject("navio")
					.flatMap(objeto -> objeto.getString("tipoRotulo"))
					.orElse("");
			barcoStatusLabel.setText(navio.isBlank() ? "Preparação revelada."
					: "Preparação revelada — sua embarcação: " + navio + ".");
			return;
		}
		JsonObject navio = privadaPreparacao.getObject("navio").orElse(null);
		if (navio != null && privadaPreparacao.getObject("decisaoPendente").isEmpty()) {
			barcoStatusLabel.setText("Escolha registrada: "
					+ navio.getString("tipoRotulo").orElse("embarcação")
					+ " — aguardando revelação.");
			return;
		}
		if (escolhaNavioPendente) {
			barcoStatusLabel.setText("Escolha secreta pendente: selecione Escuna ou Caravela.");
			return;
		}
		List<String> aguardando = new ArrayList<>();
		publicaPreparacao.getArray("aguardandoEscolha").ifPresent(array -> array.values()
				.forEach(valor -> aguardando.add(String.valueOf(valor.toJavaObject()))));
		barcoStatusLabel.setText("Escolha secreta em andamento; aguardando: "
				+ (aguardando.isEmpty() ? "confirmações" : String.join(", ", aguardando)));
	}

	void atualizarEstadoConexao(BarramentoRede.EstadoConexao estado, String detalhe) {
		habilitarControles();
	}

	private void atualizarMapa() {
		JsonArray zonas = publica.getArray("zonas").orElse(null);
		if (zonas != null && zonaCombo.getItemCount() == 0) {
			for (JsonValue valor : zonas.values()) {
				if (valor instanceof JsonObject zona) {
					String id = zona.getString("id").orElse("");
					if (!id.isBlank()) {
						zonaCombo.addItem(new Opcao(id, id));
					}
				}
			}
		}
		JsonObject posicao = publica.getObject("posicoes")
				.flatMap(posicoes -> posicoes.getObject(meuId)).orElse(null);
		String zonaAtual = posicao == null ? "" : posicao.getString("zona").orElse("");
		String portoAtual = posicao == null ? "" : posicao.getString("porto").orElse("");
		if (!zonaAtual.isBlank() && !zonaAtual.equals(ultimaZonaSelecionada)) {
			selecionarPorId(zonaCombo, zonaAtual);
			ultimaZonaSelecionada = zonaAtual;
		}
		if (zonaCombo.getSelectedItem() != null) {
			atualizarPortosDaZona(portoAtual);
		}
		atualizarAlvos();
	}

	private void atualizarAlvos() {
		String selecionado = alvoCombo.getSelectedItem() instanceof Opcao opcao ? opcao.id() : "";
		alvoCombo.removeAllItems();
		alvoCombo.addItem(new Opcao("", "Sem alvo (só testar Rastrear)"));
		JsonObject posicoes = publica.getObject("posicoes").orElse(JsonObject.empty());
		JsonObject minhaPosicao = posicoes.getObject(meuId).orElse(null);
		String zonaAtual = minhaPosicao == null ? "" : minhaPosicao.getString("zona").orElse("");
		if (!zonaAtual.isBlank()) {
			for (String jogador : posicoes.keys()) {
				if (jogador.equals(meuId)) {
					continue;
				}
				JsonObject posicao = posicoes.getObject(jogador).orElse(null);
				if (posicao != null && "MAR".equals(posicao.getString("local").orElse(""))
						&& zonaAtual.equals(posicao.getString("zona").orElse(""))) {
					alvoCombo.addItem(new Opcao(jogador, "Jogador " + jogador + " (mar " + zonaAtual + ")"));
				}
			}
			JsonArray npcs = publica.getArray("npcs").orElse(JsonArray.empty());
			for (JsonValue valor : npcs.values()) {
				if (valor instanceof JsonObject npc
						&& zonaAtual.equals(npc.getString("zona").orElse(""))) {
					String id = npc.getString("id").orElse("");
					if (!id.isBlank()) {
						String rotulo = "NPC " + id + " — " + npc.getString("capitao").orElse("?")
								+ (npc.getString("embarcacaoRotulo").isPresent()
										? " (" + npc.getString("embarcacaoRotulo").orElse("") + ")" : "");
						alvoCombo.addItem(new Opcao(id, rotulo));
					}
				}
			}
			JsonArray mercadores = publica.getArray("mercadoresPorZona").orElse(JsonArray.empty());
			for (JsonValue valor : mercadores.values()) {
				if (valor instanceof JsonObject mercador
						&& zonaAtual.equals(mercador.getString("zona").orElse(""))
						&& mercador.getBoolean("presente").orElse(false)) {
					String id = "MERCADOR-" + zonaAtual;
					alvoCombo.addItem(new Opcao(id, "Ficha de mercador (" + zonaAtual + ")"));
				}
			}
		}
		selecionarPorId(alvoCombo, selecionado);
	}

	private void atualizarArmas() {
		String selecionado = armaCombo.getSelectedItem() instanceof Opcao opcao ? opcao.id() : "";
		armaCombo.removeAllItems();
		String operacao = String.valueOf(operacaoArmaCombo.getSelectedItem());
		if ("VENDER".equals(operacao)) {
			JsonArray armas = privada.getObject("recursos")
					.flatMap(recursos -> recursos.getArray("armasEspeciais"))
					.orElse(JsonArray.empty());
			for (JsonValue valor : armas.values()) {
				String id = valor instanceof JsonObject objeto ? objeto.getString("id").orElse("")
						: valor instanceof JsonString texto ? texto.value() : "";
				if (!id.isBlank()) {
					armaCombo.addItem(new Opcao(id, id + " (possuída)"));
				}
			}
		} else {
			for (Carta carta : catalogo.cartas(TipoCarta.ARMA_ESPECIAL)) {
				String texto = carta.placeholder() ? "[placeholder] " + carta.id() : resumir(carta.texto(), 35);
				armaCombo.addItem(new Opcao(carta.id(), texto));
			}
		}
		selecionarPorId(armaCombo, selecionado);
	}

	private void atualizarEspecialistas() {
		String selecionado = especialistaCombo.getSelectedItem() instanceof Opcao opcao ? opcao.id() : "";
		especialistaCombo.removeAllItems();
		String portoAtual = portoAberto
				? privada.getObject("porto").flatMap(porto -> porto.getString("porto")).orElse("")
				: "";
		for (Carta carta : catalogo.cartas(TipoCarta.GLORIA)) {
			DetalhesCarta detalhes = carta.detalhes();
			if (detalhes.especialista() == null) {
				continue;
			}
			if (!portoAtual.isBlank() && !detalhes.local().isBlank()
					&& !portoAtual.equals(detalhes.local())) {
				continue;
			}
			String nome = detalhes.nome().isBlank() ? detalhes.especialista().name() : detalhes.nome();
			String rotulo = nome + (detalhes.local().isBlank() ? "" : " (" + detalhes.local() + ")")
					+ (carta.placeholder() || detalhes.placeholder() ? " [placeholder]" : "");
			especialistaCombo.addItem(new Opcao(carta.id(), rotulo));
		}
		selecionarPorId(especialistaCombo, selecionado);
	}

	private void atualizarPortosDaZona(String portoPreferido) {
		Opcao zona = (Opcao) zonaCombo.getSelectedItem();
		String zonaId = zona == null ? "" : zona.id();
		String selecionadoAtual = portoCombo.getSelectedItem() instanceof Opcao opcao ? opcao.id() : "";
		atualizando = true;
		try {
			portoCombo.removeAllItems();
			portoCombo.addItem(new Opcao("", "Mar (sem porto)"));
			JsonArray portos = publica.getArray("portos").orElse(null);
			if (portos != null) {
				for (JsonValue valor : portos.values()) {
					if (valor instanceof JsonObject porto) {
						String id = porto.getString("id").orElse("");
						String portoZona = porto.getString("zona").orElse("");
						if (!id.isBlank() && zonaId.equals(portoZona)) {
							portoCombo.addItem(new Opcao(id, id + " (" + portoZona + ")"));
						}
					}
				}
			}
			String alvo = portoPreferido != null ? portoPreferido : selecionadoAtual;
			selecionarPorId(portoCombo, alvo);
		} finally {
			atualizando = false;
		}
	}

	private void atualizarRecursos() {
		JsonObject recursos = privada.getObject("recursos").orElse(JsonObject.empty());
		gloriaCombo.removeAllItems();
		JsonArray cartas = recursos.getArray("cartas")
				.orElseGet(() -> recursos.getArray("cartasGloria").orElse(JsonArray.empty()));
		for (JsonValue valor : cartas.values()) {
			if (valor instanceof JsonObject carta) {
				String id = carta.getString("id").orElse("");
				String texto = carta.getString("texto").orElse("");
				if (!id.isBlank()) {
					String rotulo = id + (texto.isBlank() ? "" : " — " + resumir(texto, 45));
					gloriaCombo.addItem(new Opcao(id, rotulo));
				}
			} else if (valor instanceof JsonString texto && !texto.value().isBlank()) {
				gloriaCombo.addItem(new Opcao(texto.value(), texto.value()));
			}
		}
		cargoModel.clear();
		JsonArray cargas = recursos.getArray("carga").orElse(JsonArray.empty());
		for (JsonValue valor : cargas.values()) {
			if (valor instanceof JsonObject carga) {
				String id = carga.getString("id").orElse("");
				String mercadoria = carga.getString("mercadoria").orElse("");
				if (!id.isBlank()) {
					cargoModel.addElement(new Opcao(id, id + (mercadoria.isBlank() ? "" : " (" + mercadoria + ")")));
				}
			} else if (valor instanceof JsonString texto && !texto.value().isBlank()) {
				cargoModel.addElement(new Opcao(texto.value(), texto.value()));
			}
		}
		missaoCombo.removeAllItems();
		JsonArray missoes = publica.getArray("missoes").orElse(JsonArray.empty());
		for (JsonValue valor : missoes.values()) {
			if (valor instanceof JsonObject missao) {
				String id = missao.getString("id").orElse("");
				String status = missao.getString("status").orElse("");
				String texto = missao.getString("texto").orElse("");
				if (!id.isBlank()) {
					missaoCombo.addItem(new Opcao(id, id + " [" + status + "] " + resumir(texto, 30)));
				}
			}
		}
		atualizarArmas();
	}

	private void atualizarDecisao() {
		JsonObject decisao = payload.getObject("decisaoPendente")
				.orElseGet(() -> privada.getObject("decisaoPendente").orElse(null));
		String aguardando = payload.getString("aguardandoJogador").orElse("");
		decisaoMinha = decisao != null && !encerrada;
		decisaoDadosModel.clear();
		decisaoDadosList.clearSelection();
		if (decisaoMinha) {
			decisaoStatusLabel.setText("Sua decisão pendente:");
			decisaoDescricaoArea.setText(decisao.getString("descricao").orElse("Escolha uma opção"));
			decisaoOpcoesCombo.removeAllItems();
			JsonArray opcoes = decisao.getArray("opcoes").orElse(JsonArray.empty());
			for (JsonValue valor : opcoes.values()) {
				String opcao = String.valueOf(valor.toJavaObject());
				decisaoOpcoesCombo.addItem(new Opcao(opcao, opcao));
			}
			JsonArray dados = decisao.getArray("dadosSelecionaveis").orElse(JsonArray.empty());
			for (JsonValue valor : dados.values()) {
				Integer indice = indiceDe(valor);
				if (indice != null) {
					decisaoDadosModel.addElement(new Opcao(String.valueOf(indice), "Dado " + (indice + 1)));
				}
			}
			selecionarAba(2);
		} else if (!aguardando.isBlank()) {
			decisaoStatusLabel.setText("Aguardando decisão de " + aguardando + " (sem avançar automaticamente).");
			decisaoDescricaoArea.setText("");
			decisaoOpcoesCombo.removeAllItems();
			selecionarAba(2);
		} else {
			decisaoStatusLabel.setText("Nenhuma decisão pendente.");
			decisaoDescricaoArea.setText("");
			decisaoOpcoesCombo.removeAllItems();
		}
	}

	private static Integer indiceDe(JsonValue valor) {
		try {
			if (valor instanceof JsonNumber numero) {
				return numero.value().intValueExact();
			}
			if (valor instanceof JsonString texto) {
				return Integer.parseInt(texto.value().trim());
			}
		} catch (RuntimeException e) {
			return null;
		}
		return null;
	}

	private void atualizarPorto() {
		JsonObject porto = privada.getObject("porto").orElse(null);
		portoAberto = porto != null;
		ofertaModel.clear();
		if (portoAberto) {
			String portoId = porto.getString("porto").orElse("");
			StringBuilder status = new StringBuilder("Ação de porto em ").append(portoId);
			JsonArray usadas = porto.getArray("atividadesUtilizadas").orElse(JsonArray.empty());
			if (!usadas.values().isEmpty()) {
				List<String> nomes = new ArrayList<>();
				for (JsonValue valor : usadas.values()) {
					nomes.add(String.valueOf(valor.toJavaObject()));
				}
				status.append(" | usadas: ").append(String.join(", ", nomes));
			}
			if (porto.getBoolean("vendasBloqueadas").orElse(false)) {
				status.append(" | vendas bloqueadas");
			}
			if (porto.getBoolean("compraEmAndamento").orElse(false)) {
				status.append(" | consulta de compra aberta");
			}
			portoStatusLabel.setText(status.toString());
			JsonArray oferta = porto.getArray("oferta").orElse(JsonArray.empty());
			for (JsonValue valor : oferta.values()) {
				if (valor instanceof JsonObject item) {
					String id = item.getString("id").orElse("");
					String mercadoria = item.getString("mercadoria").orElse("");
					int quantidade = item.getNumber("quantidadeNaOferta").map(BigDecimal::intValue).orElse(1);
					if (!id.isBlank()) {
						ofertaModel.addElement(new Opcao(id,
								id + " (" + (mercadoria.isBlank() ? "?" : mercadoria) + " ×" + quantidade + ")"));
					}
				}
			}
			if (porto.getBoolean("compraEmAndamento").orElse(false)) {
				portoAbas.setSelectedIndex(1);
			}
			selecionarAba(1);
		} else {
			portoStatusLabel.setText("Ação de porto não iniciada. Entre em um porto e abra a ação para negociar.");
		}
		atualizarEspecialistas();
	}

	private void atualizarSaque() {
		boolean estavaDisponivel = saqueDisponivel;
		JsonObject saque = privada.getObject("saquePendente").orElse(null);
		saqueDisponivel = saque != null && !encerrada;
		if (saqueDisponivel) {
			int ouroDisponivel = saque.getNumber("ouroDisponivel").map(BigDecimal::intValue).orElse(0);
			saqueOuroField.setToolTipText("Máximo disponível: " + ouroDisponivel);
			if (!estavaDisponivel) {
				saqueOuroField.setText("0");
				saqueRumorCheck.setSelected(false);
				saqueCapturarCheck.setSelected(false);
			}
			preencherSaque(saqueCargasModel, saqueCargasList, saque.getArray("cargas").orElse(JsonArray.empty()));
			preencherSaque(saqueCartasModel, saqueCartasList,
					saque.getArray("cartasGloria").orElse(JsonArray.empty()));
			preencherSaque(saqueArmasModel, saqueArmasList, saque.getArray("armas").orElse(JsonArray.empty()));
			preencherSaque(saqueEspecialistasModel, saqueEspecialistasList,
					saque.getArray("especialistas").orElse(JsonArray.empty()));
			saqueRumorCheck.setText("Rumor"
					+ (saque.getString("rumor").filter(texto -> !texto.isBlank()).isPresent() ? " disponível" : ""));
			saqueCapturarCheck.setEnabled(saque.getBoolean("podeCapturarNavio").orElse(false));
			StringBuilder texto = new StringBuilder();
			stringAppend(texto, "Alvo: ", saque.getString("alvo").orElse(""));
			stringAppend(texto, " | tipo: ", saque.getString("tipoAlvo").orElse(""));
			texto.append(" | ouro: ").append(ouroDisponivel);
			texto.append(" | cargas: ").append(contar(saque.getArray("cargas").orElse(JsonArray.empty())));
			texto.append(" | cartas: ").append(contar(saque.getArray("cartasGloria").orElse(JsonArray.empty())));
			texto.append(" | armas: ").append(contar(saque.getArray("armas").orElse(JsonArray.empty())));
			texto.append(" | especialistas: ").append(contar(saque.getArray("especialistas").orElse(JsonArray.empty())));
			texto.append(" | navio: ").append(saque.getBoolean("podeCapturarNavio").orElse(false)
					? "capturável" : "não capturável");
			saqueInfoArea.setText(texto.toString());
			selecionarAba(3);
		} else {
			saqueCargasModel.clear();
			saqueCartasModel.clear();
			saqueArmasModel.clear();
			saqueEspecialistasModel.clear();
			saqueOuroField.setText("0");
			saqueRumorCheck.setSelected(false);
			saqueCapturarCheck.setSelected(false);
			saqueInfoArea.setText("Nenhum saque pendente.");
		}
	}

	private static void preencherSaque(DefaultListModel<Opcao> modelo, JList<Opcao> lista, JsonArray itens) {
		List<String> selecionados = idsSelecionados(lista);
		modelo.clear();
		for (JsonValue valor : itens.values()) {
			String id = "";
			String rotulo = "";
			if (valor instanceof JsonObject objeto) {
				id = objeto.getString("id").orElse("");
				String mercadoria = objeto.getString("mercadoria").orElse(objeto.getString("texto").orElse(""));
				rotulo = id + (mercadoria.isBlank() ? "" : " (" + mercadoria + ")");
			} else if (valor instanceof JsonString texto && !texto.value().isBlank()) {
				id = texto.value();
				rotulo = id;
			}
			if (!id.isBlank()) {
				modelo.addElement(new Opcao(id, rotulo));
			}
		}
		if (!selecionados.isEmpty()) {
			List<Integer> indices = new ArrayList<>();
			for (int i = 0; i < modelo.getSize(); i++) {
				if (selecionados.contains(modelo.getElementAt(i).id())) {
					indices.add(i);
				}
			}
			lista.setSelectedIndices(indices.stream().mapToInt(Integer::intValue).toArray());
		}
	}

	private static void stringAppend(StringBuilder sb, String prefixo, String valor) {
		if (valor != null && !valor.isBlank()) {
			sb.append(prefixo).append(valor);
		}
	}

	private static int contar(JsonArray array) {
		return array == null ? 0 : array.values().size();
	}

	private void selecionarAba(int indice) {
		if (indice >= 0 && indice < abas.getTabCount()) {
			abas.setSelectedIndex(indice);
		}
	}

	private void habilitarControles() {
		boolean clientePronto = enviador != null;
		boolean emPartida = clientePronto && !meuId.isBlank() && !encerrada;
		boolean podeAgir = emPartida && meuTurno && !decisaoMinha
				&& payload.getString("aguardandoJogador").orElse("").isBlank();
		moverButton.setEnabled(podeAgir);
		rastrearButton.setEnabled(podeAgir);
		investigarRumorMarButton.setEnabled(podeAgir);
		passarButton.setEnabled(podeAgir);
		aposentarButton.setEnabled(podeAgir);
		usarGloriaButton.setEnabled(podeAgir && gloriaCombo.getSelectedItem() != null);
		enterrarButton.setEnabled(podeAgir);
		declararButton.setEnabled(emPartida && !decisaoMinha
				&& payload.getString("aguardandoJogador").orElse("").isBlank());
		zonaCombo.setEnabled(podeAgir);
		portoCombo.setEnabled(podeAgir);
		alvoCombo.setEnabled(podeAgir);
		responderDecisaoButton.setEnabled(decisaoMinha && emPartida);
		decisaoOpcoesCombo.setEnabled(decisaoMinha);
		decisaoDadosList.setEnabled(decisaoMinha && decisaoDadosModel.getSize() > 0);
		abrirPortoButton.setEnabled(podeAgir && !portoAberto && emPorto()
				&& !publica.getBoolean("acaoPortoUtilizada").orElse(false));
		portoAbas.setEnabled(podeAgir && portoAberto);
		venderButton.setEnabled(podeAgir && portoAberto);
		consultarButton.setEnabled(podeAgir && portoAberto
				&& !privada.getObject("porto").flatMap(p -> p.getBoolean("compraEmAndamento")).orElse(false));
		comprarButton.setEnabled(podeAgir && portoAberto && ofertaModel.getSize() > 0);
		estaleiroButton.setEnabled(podeAgir && portoAberto);
		armaCombo.setEnabled(podeAgir && portoAberto);
		recrutarButton.setEnabled(podeAgir && portoAberto);
		missaoButton.setEnabled(podeAgir && portoAberto);
		rumorButton.setEnabled(podeAgir && portoAberto);
		investigarRumorPortoButton.setEnabled(podeAgir && portoAberto);
		especialistaCombo.setEnabled(podeAgir && portoAberto);
		especialistaButton.setEnabled(podeAgir && portoAberto
				&& especialistaCombo.getSelectedItem() != null);
		saquearTudoButton.setEnabled(saqueDisponivel && emPartida);
		capturarNavioButton.setEnabled(saqueDisponivel && emPartida);
		ignorarSaqueButton.setEnabled(saqueDisponivel && emPartida);
		JsonObject saque = privada.getObject("saquePendente").orElse(null);
		boolean saqueEditavel = saqueDisponivel && emPartida;
		saqueOuroField.setEnabled(saqueEditavel);
		saqueCargasList.setEnabled(saqueEditavel);
		saqueCartasList.setEnabled(saqueEditavel);
		saqueArmasList.setEnabled(saqueEditavel);
		saqueEspecialistasList.setEnabled(saqueEditavel);
		saqueRumorCheck.setEnabled(saqueEditavel && saque != null
				&& saque.getString("rumor").filter(texto -> !texto.isBlank()).isPresent());
		saqueCapturarCheck.setEnabled(saqueEditavel && saque != null
				&& saque.getBoolean("podeCapturarNavio").orElse(false));
		aplicarSelecaoSaqueButton.setEnabled(saqueEditavel);
		boolean clienteConectado = sessao == null ? clientePronto
				: sessao.cliente() != null && sessao.cliente().conectado();
		boolean podeEscolherNavio = escolhaNavioPendente && !preparacaoRevelada && clienteConectado;
		escolherEscunaButton.setEnabled(podeEscolherNavio);
		escolherCaravelaButton.setEnabled(podeEscolherNavio);
	}

	private boolean emPorto() {
		JsonObject posicao = publica.getObject("posicoes")
				.flatMap(posicoes -> posicoes.getObject(meuId)).orElse(null);
		return posicao != null && "PORTO".equals(posicao.getString("local").orElse(""));
	}

	private void enviarMovimento() {
		Opcao zona = (Opcao) zonaCombo.getSelectedItem();
		if (zona == null || zona.id().isBlank()) {
			mostrarFeedback("Selecione a zona de destino.", new Color(0xD9534F));
			return;
		}
		JsonObject.Builder comando = JsonObject.builder()
				.put("acao", Partida.ACAO_MOVER)
				.put("zona", zona.id());
		if (portoCombo.getSelectedItem() instanceof Opcao porto && !porto.id().isBlank()) {
			comando.put("porto", porto.id());
		}
		enviar(comando.build(), "Mover para " + zona.id());
	}

	private void enviarRastreio(boolean investigarRumor) {
		JsonObject.Builder comando = JsonObject.builder().put("acao", Partida.ACAO_RASTREAR);
		if (investigarRumor) {
			comando.put("investigarRumor", true);
		} else if (alvoCombo.getSelectedItem() instanceof Opcao alvo && !alvo.id().isBlank()) {
			comando.put("alvo", alvo.id());
		}
		enviar(comando.build(), investigarRumor ? "Investigar rumor no mar" : "Rastrear");
	}

	private void enviarUsoGloria() {
		Opcao carta = (Opcao) gloriaCombo.getSelectedItem();
		if (carta == null) {
			mostrarFeedback("Selecione uma carta de glória.", new Color(0xD9534F));
			return;
		}
		enviar(JsonObject.builder()
				.put("acao", Partida.ACAO_USAR_CARTA_GLORIA)
				.put("carta", carta.id())
				.build(), "Usar carta de glória");
	}

	private void enviarDecisao() {
		JsonObject decisao = payload.getObject("decisaoPendente")
				.orElseGet(() -> privada.getObject("decisaoPendente").orElse(null));
		if (decisao == null) {
			return;
		}
		JsonObject.Builder comando = JsonObject.builder()
				.put("acao", Partida.ACAO_RESOLVER_DECISAO)
				.put("decisaoId", decisao.getString("id").orElse(""));
		if (decisaoOpcoesCombo.getSelectedItem() instanceof Opcao opcao) {
			comando.put("opcao", opcao.id());
		}
		List<JsonValue> dados = new ArrayList<>();
		for (Opcao selecionado : decisaoDadosList.getSelectedValuesList()) {
			try {
				dados.add(new JsonNumber(BigDecimal.valueOf(Integer.parseInt(selecionado.id()))));
			} catch (NumberFormatException ignored) {
				// índice inválido não é enviado
			}
		}
		if (!dados.isEmpty()) {
			comando.put("dados", JsonArray.of(dados.toArray(JsonValue[]::new)));
		}
		enviar(comando.build(), "Resolver decisão");
	}

	private void enviarVenda() {
		List<String> ids = idsSelecionados(cargoList);
		if (ids.isEmpty()) {
			mostrarFeedback("Selecione ao menos uma carga para vender.", new Color(0xD9534F));
			return;
		}
		enviar(JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", AcaoPorto.ATIVIDADE_VENDER)
				.put("cargas", JsonArray.ofStrings(ids))
				.build(), "Vender cargas");
	}

	private void enviarCompra() {
		List<String> ids = idsSelecionados(ofertaList);
		if (ids.isEmpty()) {
			mostrarFeedback("Selecione ao menos uma carga da oferta.", new Color(0xD9534F));
			return;
		}
		enviar(JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", AcaoPorto.ATIVIDADE_COMPRAR)
				.put("cargas", JsonArray.ofStrings(ids))
				.build(), "Comprar cargas");
	}

	private void enviarEstaleiro() {
		String servico = String.valueOf(servicoCombo.getSelectedItem());
		JsonObject.Builder comando = JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", AcaoPorto.ATIVIDADE_ESTALEIRO)
				.put("servico", servico);
		if (AcaoPorto.SERVICO_COMPRAR_NAVIO.equals(servico)) {
			if (navioCombo.getSelectedItem() instanceof Opcao navio) {
				comando.put("navio", navio.id());
			}
		} else if (AcaoPorto.SERVICO_REPARAR.equals(servico)) {
			if (localCombo.getSelectedItem() instanceof Opcao local) {
				comando.put("local", local.id());
			}
			Integer pontos = lerInteiro(pontosField);
			if (pontos != null) {
				comando.put("pontos", BigDecimal.valueOf(pontos));
			}
		} else if (AcaoPorto.SERVICO_ARMA_ESPECIAL.equals(servico)) {
			if (!(armaCombo.getSelectedItem() instanceof Opcao arma)) {
				mostrarFeedback("Selecione a arma especial.", new Color(0xD9534F));
				return;
			}
			comando.put("arma", arma.id())
					.put("operacao", String.valueOf(operacaoArmaCombo.getSelectedItem()));
		}
		enviar(comando.build(), "Estaleiro: " + servico);
	}

	private void enviarRecrutamento() {
		JsonObject.Builder comando = JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", AcaoPorto.ATIVIDADE_RECRUTAR);
		Integer tripulantes = lerInteiro(tripulantesField);
		if (tripulantes != null && tripulantes >= 0) {
			comando.put("tripulantes", BigDecimal.valueOf(tripulantes));
		}
		enviar(comando.build(), "Recrutar tripulação");
	}

	private void enviarMissao() {
		if (!(missaoCombo.getSelectedItem() instanceof Opcao missao)) {
			mostrarFeedback("Selecione uma missão.", new Color(0xD9534F));
			return;
		}
		enviar(JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", AcaoPorto.ATIVIDADE_MISSAO)
				.put("operacao", String.valueOf(operacaoMissaoCombo.getSelectedItem()))
				.put("missao", missao.id())
				.build(), "Missão: " + missao.id());
	}

	private void enviarAtividadeRumor(String operacao) {
		enviar(JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", AcaoPorto.ATIVIDADE_RUMOR)
				.put("operacao", operacao)
				.build(), "Rumor: " + operacao);
	}

	private void enviarEspecialista() {
		if (!(especialistaCombo.getSelectedItem() instanceof Opcao especialista)) {
			mostrarFeedback("Selecione um especialista disponível no porto.", new Color(0xD9534F));
			return;
		}
		enviar(JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", AcaoPorto.ATIVIDADE_ESPECIALISTA)
				.put("carta", especialista.id())
				.build(), "Contratar especialista " + especialista.id());
	}

	private void enviarEnterroPorto() {
		enviarEnterro(enterrarQtdField, "Enterrar ouro no porto");
	}

	private void enviarEnterro(JTextField campo, String descricao) {
		Integer quantidade = lerInteiro(campo);
		if (quantidade == null || quantidade <= 0) {
			mostrarFeedback("Informe uma quantidade positiva de ouro.", new Color(0xD9534F));
			return;
		}
		enviar(JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", AcaoPorto.ATIVIDADE_ENTERRAR_OURO)
				.put("quantidade", BigDecimal.valueOf(quantidade))
				.build(), descricao);
	}

	private void enviarSaque(String modo) {
		enviar(JsonObject.builder()
				.put("acao", Partida.ACAO_APLICAR_SAQUE)
				.put("modo", modo)
				.build(), "Saque: " + modo);
	}

	private void enviarSelecaoSaque() {
		Integer ouro = lerInteiro(saqueOuroField);
		if (ouro == null || ouro < 0) {
			mostrarFeedback("Informe uma quantidade não negativa de ouro para o saque.", new Color(0xD9534F));
			return;
		}
		List<String> cargas = idsSelecionados(saqueCargasList);
		List<String> cartas = idsSelecionados(saqueCartasList);
		List<String> armas = idsSelecionados(saqueArmasList);
		List<String> especialistas = idsSelecionados(saqueEspecialistasList);
		boolean rumor = saqueRumorCheck.isSelected();
		boolean capturar = saqueCapturarCheck.isSelected();
		if (ouro == 0 && cargas.isEmpty() && cartas.isEmpty() && armas.isEmpty() && especialistas.isEmpty()
				&& !rumor && !capturar) {
			mostrarFeedback("Selecione ao menos um item para o saque ou use Ignorar saque.", new Color(0xD9534F));
			return;
		}
		enviar(JsonObject.builder()
				.put("acao", Partida.ACAO_APLICAR_SAQUE)
				.put("modo", "SELECAO")
				.put("ouro", BigDecimal.valueOf(ouro))
				.put("cargas", JsonArray.ofStrings(cargas))
				.put("cartas", JsonArray.ofStrings(cartas))
				.put("rumor", rumor)
				.put("armas", JsonArray.ofStrings(armas))
				.put("especialistas", JsonArray.ofStrings(especialistas))
				.put("capturarNavio", capturar)
				.build(), "Saque: seleção");
	}

	private void enviarEscolhaNavio(TipoNavio tipo) {
		if (!escolhaNavioPendente || preparacaoRevelada) {
			mostrarFeedback("Não há escolha secreta de embarcação pendente.", new Color(0xD9534F));
			return;
		}
		if (tipo == null || !tipo.escolhaInicial()) {
			mostrarFeedback("Escolha inicial deve ser Escuna ou Caravela.", new Color(0xD9534F));
			return;
		}
		enviar(JsonObject.builder()
				.put("acao", Preparacao.ACAO_ESCOLHER_NAVIO)
				.put("navio", tipo.name())
				.build(), "Escolha secreta: " + tipo.rotulo());
	}

	private void enviar(JsonObject comando, String descricao) {
		if (enviador == null) {
			mostrarFeedback("Sem conexão ativa para enviar comandos.", new Color(0xD9534F));
			return;
		}
		mostrarFeedback("Enviando: " + descricao + "...", corNormal);
		Thread.ofVirtual().name("mermar-acao-ui").start(() -> {
			try {
				enviador.enviar(comando);
			} catch (Exception e) {
				String mensagem = e.getMessage() == null || e.getMessage().isBlank()
						? e.getClass().getSimpleName() : e.getMessage();
				SwingUtilities.invokeLater(() -> mostrarFeedback("Falha ao enviar: " + mensagem, new Color(0xD9534F)));
			}
		});
	}

	private static List<String> idsSelecionados(JList<Opcao> lista) {
		List<String> ids = new ArrayList<>();
		for (Opcao opcao : lista.getSelectedValuesList()) {
			if (opcao != null && !opcao.id().isBlank()) {
				ids.add(opcao.id());
			}
		}
		return ids;
	}

	private static Integer lerInteiro(JTextField campo) {
		String texto = campo.getText() == null ? "" : campo.getText().trim();
		if (texto.isEmpty()) {
			return null;
		}
		try {
			return Integer.parseInt(texto);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static void selecionarPorId(JComboBox<Opcao> combo, String id) {
		for (int i = 0; i < combo.getItemCount(); i++) {
			if (combo.getItemAt(i).id().equals(id)) {
				combo.setSelectedIndex(i);
				return;
			}
		}
	}

	private static String resumir(String texto, int limite) {
		String limpo = texto == null ? "" : texto.replace('\n', ' ').trim();
		return limpo.length() <= limite ? limpo : limpo.substring(0, limite) + "...";
	}

	JTabbedPane abas() {
		return abas;
	}

	String textoBarco() {
		return barcoStatusLabel.getText();
	}

	private void mostrarFeedback(String texto, Color cor) {
		feedbackLabel.setText(texto == null ? "" : texto);
		feedbackLabel.setForeground(cor);
		feedbackLabel.setToolTipText(texto);
	}

	String textoFeedback() {
		return feedbackLabel.getText();
	}
}
