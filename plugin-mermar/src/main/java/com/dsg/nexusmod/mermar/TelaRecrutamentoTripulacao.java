package com.dsg.nexusmod.mermar;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.imageio.ImageIO;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.json.JsonValue;
import com.dsg.nexusmod.mermar.dominio.AcaoPorto;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.dominio.Partida;
import com.dsg.nexusmod.mermar.rede.BarramentoRede;

/**
 * Tela dedicada do recrutamento na taverna do porto. Ao abrir, executa o teste
 * de Liderança no servidor e mostra os dados; em caso de sucesso a tripulação
 * é completada sem custo, e em caso de falha o jogador escolhe quantos
 * marinheiros contratar por 2 Ouro cada, respeitando as vagas e o saldo.
 */
final class TelaRecrutamentoTripulacao extends TelaComercioPorto {

	private static final long serialVersionUID = 1L;
	private static final Logger LOG = LoggerFactory.getLogger(TelaRecrutamentoTripulacao.class);
	private static final String RECURSO_MAPA = "mermar/arte/arte_tabuleiro.jpeg";
	private static final int CUSTO_POR_TRIPULANTE = 2;
	private static volatile BufferedImage fundoMapa;
	private static volatile boolean fundoMapaCarregado;

	record DadoUi(String face, boolean sucesso, int valorNumerico) {

		String rotulo() {
			return sucesso ? "SUCESSO" : "FALHA";
		}

		int pips() {
			if (valorNumerico > 0) {
				return Math.min(4, valorNumerico);
			}
			return switch (face == null ? "" : face) {
				case "UM" -> 1;
				case "DOIS" -> 2;
				case "TRES" -> 3;
				case "QUATRO" -> 4;
				default -> 0;
			};
		}
	}

	private final PainelAtividade painelAtividade = new PainelAtividade();
	private final PainelTeste painelTeste = new PainelTeste();
	private final PainelRecrutamento painelRecrutamento = new PainelRecrutamento();
	private final JLabel feedbackExtra = new JLabel("", SwingConstants.CENTER);

	private String periciaTeste = "Liderança";
	private List<DadoUi> dados = List.of();
	private int sucessosDados;
	private int totalDados;
	private Boolean sucesso;
	private boolean testeRecebido;
	private boolean resultadoAplicado;
	private boolean confirmacaoEnviada;
	private boolean confirmacaoAutomatica;
	private boolean selecaoAjustada;
	private int selecionados;
	private int contratados;
	private int custoAplicado;
	private int tripulacaoAtual;
	private int capacidadeTripulacao;
	private int faltantes;
	private String efeitoRelatado = "";
	private String mensagemErro = "";
	private boolean iniciadoTeste;

	TelaRecrutamentoTripulacao(Catalogo catalogo, Enviador enviador, BarramentoRede barramento,
			Runnable aoVoltar) {
		super(catalogo, enviador, barramento, aoVoltar, "CONTRATAR TRIPULAÇÃO");
		botaoConfirmar.setName("confirmarRecrutamento");
		botaoConfirmar.setFont(EstiloComercioPorto.fonte(Font.BOLD, 13f));
		botaoConfirmar.setToolTipText("Aplica o recrutamento e retorna ao porto");
		botaoVoltar.setText("FECHAR / RETORNAR AO PORTO");
		botaoVoltar.setName("fecharRecrutamento");
		botaoVoltar.setToolTipText("Fecha o recrutamento sem confirmar");
		feedbackExtra.setForeground(EstiloComercioPorto.TINTA_SUAVE);
		feedbackExtra.setFont(EstiloComercioPorto.fonteSans(Font.BOLD, 11f));

		painelAtividade.setLayout(new GridLayout(1, 2, 14, 0));
		painelAtividade.setOpaque(false);
		painelAtividade.setBorder(BorderFactory.createEmptyBorder(48, 24, 10, 24));
		painelAtividade.add(painelTeste);
		painelAtividade.add(painelRecrutamento);
		definirCentro(painelAtividade);

		JPanel rodape = new JPanel(new BorderLayout(0, 4));
		rodape.setOpaque(false);
		rodape.add(feedbackExtra, BorderLayout.NORTH);
		JPanel botoes = new JPanel(new FlowLayout(FlowLayout.CENTER, 14, 6));
		botoes.setOpaque(false);
		botoes.add(botaoConfirmar);
		botoes.add(botaoVoltar);
		rodape.add(botoes, BorderLayout.CENTER);
		definirRodape(rodape);

		getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
				"mermar-fechar-recrutamento");
		getActionMap().put("mermar-fechar-recrutamento", new AbstractAction() {
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed(ActionEvent evento) {
				cancelar();
			}
		});
	}

	@Override
	protected boolean ehTelaCompra() {
		return false;
	}

	@Override
	protected String textoLegenda() {
		return "Recrutamento na taverna — teste de Liderança e contratação de tripulantes";
	}

	@Override
	String statusRodape() {
		return "Recrutamento na taverna — confirme para voltar ao porto.";
	}

	@Override
	protected void aoIniciar() {
		if (enviador == null) {
			mensagemErro = "Sem conexão ativa para enviar comandos.";
			atualizarControles();
			return;
		}
		if (atividadeUsada(AcaoPorto.ATIVIDADE_RECRUTAR)) {
			mensagemErro = "O recrutamento já foi realizado nesta ação de porto.";
			atualizarControles();
			return;
		}
		if (tripulacaoAtual >= capacidadeTripulacao && capacidadeTripulacao > 0) {
			mensagemErro = "A tripulação já está completa.";
			atualizarControles();
			return;
		}
		iniciarTeste();
	}

	private void iniciarTeste() {
		if (iniciadoTeste) {
			return;
		}
		iniciadoTeste = true;
		enviar(JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", AcaoPorto.ATIVIDADE_RECRUTAR)
				.put("operacao", AcaoPorto.RECRUTAMENTO_TESTAR)
				.build(), "Teste de Liderança para recrutar");
	}

	@Override
	protected void aoAtualizar() {
		JsonObject navio = recursos.getObject("navio").orElse(JsonObject.empty());
		int capacidade = inteiro(navio, "tripulacao", capacidadeTripulacao);
		if (capacidade > 0) {
			capacidadeTripulacao = capacidade;
		}
		if (recursos.getNumber("tripulacaoAtual").isPresent()) {
			tripulacaoAtual = inteiro(recursos, "tripulacaoAtual", tripulacaoAtual);
		} else if (tripulacaoAtual <= 0 && capacidadeTripulacao > 0) {
			tripulacaoAtual = capacidadeTripulacao;
		}
		faltantes = Math.max(0, capacidadeTripulacao - tripulacaoAtual);
		if (!resultadoAplicado && sucesso == null && !selecaoAjustada) {
			selecionados = 0;
		} else if (!resultadoAplicado && Boolean.FALSE.equals(sucesso) && !selecaoAjustada) {
			selecionados = Math.min(faltantes, ouro / CUSTO_POR_TRIPULANTE);
		}
		atualizarLegenda();
		atualizarControles();
	}

	private void atualizarLegenda() {
		if (!mensagemErro.isBlank()) {
			feedbackExtra.setText(" ");
			return;
		}
		if (!testeRecebido) {
			feedbackExtra.setText("Rolando o teste de Liderança...");
		} else if (Boolean.TRUE.equals(sucesso) && !resultadoAplicado) {
			feedbackExtra.setText("Sucesso! A tripulação será completada até o limite da embarcação.");
		} else if (Boolean.TRUE.equals(sucesso)) {
			feedbackExtra.setText("Recrutamento concluído sem custo de Ouro.");
		} else if (resultadoAplicado) {
			feedbackExtra.setText(efeitoRelatado);
		} else {
			feedbackExtra.setText("Falha no teste: cada marinheiro custa 2 Ouro.");
		}
	}

	@Override
	protected void confirmar() {
		if (resultadoAplicado) {
			operacaoConfirmada = true;
			concluirEVoltar();
			return;
		}
		if (!mensagemErro.isBlank() || !testeRecebido || sucesso == null || confirmacaoEnviada) {
			return;
		}
		if (Boolean.TRUE.equals(sucesso)) {
			enviarConfirmacao(faltantes);
		} else {
			enviarConfirmacao(selecionados);
		}
	}

	@Override
	protected void cancelar() {
		if (iniciadoTeste && !resultadoAplicado) {
			enviarCancelamento();
		}
		super.cancelar();
	}

	private void enviarConfirmacao(int quantidade) {
		if (confirmacaoEnviada || enviador == null) {
			return;
		}
		confirmacaoEnviada = true;
		confirmacaoAutomatica = Boolean.TRUE.equals(sucesso);
		JsonObject comando = JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", AcaoPorto.ATIVIDADE_RECRUTAR)
				.put("operacao", AcaoPorto.RECRUTAMENTO_CONFIRMAR)
				.put("tripulantes", BigDecimal.valueOf(Math.max(0, quantidade)))
				.build();
		atualizarControles();
		enviar(comando, "Confirmar recrutamento");
	}

	private void enviarCancelamento() {
		if (enviador == null) {
			return;
		}
		Thread.ofVirtual().name("mermar-recrutamento-cancelar").start(() -> {
			try {
				enviador.enviar(JsonObject.builder()
						.put("acao", Partida.ACAO_PORTO)
						.put("atividade", AcaoPorto.ATIVIDADE_RECRUTAR)
						.put("operacao", AcaoPorto.RECRUTAMENTO_CANCELAR)
						.build());
			} catch (Exception e) {
				LOG.debug("Falha ao cancelar recrutamento pendente", e);
			}
		});
	}

	@Override
	protected boolean aoResultadoAplicado(JsonObject resultado) {
		String operacao = resultado.getString("operacao").orElse("").trim().toUpperCase(Locale.ROOT);
		if (AcaoPorto.RECRUTAMENTO_TESTAR.equals(operacao)) {
			processarTeste(resultado);
			return false;
		}
		if (AcaoPorto.RECRUTAMENTO_CONFIRMAR.equals(operacao)) {
			processarConfirmacao(resultado);
			if (confirmacaoAutomatica) {
				confirmacaoAutomatica = false;
				return false;
			}
			return true;
		}
		return false;
	}

	@Override
	protected void aoErroRecebido(String codigo, String mensagem) {
		mensagemErro = codigo + ": " + mensagem;
		confirmacaoEnviada = false;
		atualizarLegenda();
		atualizarControles();
	}

	@Override
	protected void aoFalhaEnvio(String mensagem) {
		mensagemErro = "Falha ao enviar: " + mensagem;
		confirmacaoEnviada = false;
		atualizarLegenda();
		atualizarControles();
	}

	private void processarTeste(JsonObject resultado) {
		testeRecebido = true;
		mensagemErro = "";
		sucesso = resultado.getBoolean("sucesso").orElse(false);
		capacidadeTripulacao = inteiro(resultado, "capacidade", capacidadeTripulacao);
		tripulacaoAtual = inteiro(resultado, "tripulacaoAtual", tripulacaoAtual);
		faltantes = inteiro(resultado, "faltantes",
				Math.max(0, capacidadeTripulacao - tripulacaoAtual));
		ouro = inteiro(resultado, "ouro", ouro);
		lerTeste(resultado.getObject("teste").orElse(null));
		if (Boolean.TRUE.equals(sucesso)) {
			selecionados = faltantes;
			selecaoAjustada = false;
			enviarConfirmacao(faltantes);
		} else {
			selecionados = Math.min(faltantes, ouro / CUSTO_POR_TRIPULANTE);
			selecaoAjustada = false;
			confirmacaoEnviada = false;
		}
		atualizarLegenda();
		atualizarControles();
	}

	private void processarConfirmacao(JsonObject resultado) {
		resultadoAplicado = true;
		confirmacaoEnviada = false;
		mensagemErro = "";
		sucesso = resultado.getBoolean("sucesso").orElse(sucesso);
		contratados = inteiro(resultado, "contratados", 0);
		custoAplicado = inteiro(resultado, "custo", 0);
		capacidadeTripulacao = inteiro(resultado, "capacidade", capacidadeTripulacao);
		tripulacaoAtual = inteiro(resultado, "tripulacaoAtual", tripulacaoAtual);
		ouro = inteiro(resultado, "ouro", ouro);
		faltantes = Math.max(0, capacidadeTripulacao - tripulacaoAtual);
		if (dados.isEmpty()) {
			lerTeste(resultado.getObject("teste").orElse(null));
		}
		selecionados = contratados;
		selecaoAjustada = true;
		if (Boolean.TRUE.equals(sucesso)) {
			efeitoRelatado = contratados > 0
					? "Tripulação completada até o limite da embarcação (+" + contratados
							+ (contratados == 1 ? " Marinheiro" : " Marinheiros") + ") — custo 0 Ouro."
					: "A tripulação já estava completa — custo 0 Ouro.";
		} else if (contratados > 0) {
			efeitoRelatado = "Contratados " + contratados
					+ (contratados == 1 ? " marinheiro" : " marinheiros") + " por " + custoAplicado
					+ " Ouro (2 Ouro por tripulante).";
		} else if (faltantes <= 0) {
			efeitoRelatado = "A tripulação já estava completa.";
		} else if (ouro < CUSTO_POR_TRIPULANTE) {
			efeitoRelatado = "Ouro insuficiente para contratar marinheiros.";
		} else {
			efeitoRelatado = "Nenhum marinheiro contratado.";
		}
		atualizarLegenda();
		atualizarControles();
	}

	private void lerTeste(JsonObject teste) {
		if (teste == null) {
			dados = List.of();
			sucessosDados = 0;
			totalDados = 0;
			return;
		}
		periciaTeste = rotuloPericia(teste.getString("pericia").orElse("LIDERANCA"));
		List<DadoUi> lidos = new ArrayList<>();
		for (JsonValue valor : teste.getArray("dados").orElse(JsonArray.empty()).values()) {
			if (valor instanceof JsonObject dado) {
				lidos.add(new DadoUi(dado.getString("face").orElse(""),
						dado.getBoolean("sucesso").orElse(false),
						dado.getNumber("valorNumerico").map(BigDecimal::intValue).orElse(0)));
			}
		}
		dados = List.copyOf(lidos);
		sucessosDados = inteiro(teste, "sucessos", 0);
		totalDados = inteiro(teste, "quantidadeDados", dados.size());
	}

	void alterarSelecao(int delta) {
		if (!podeAlterarSelecao()) {
			return;
		}
		int maximo = Math.min(faltantes, ouro / CUSTO_POR_TRIPULANTE);
		int novo = Math.max(0, Math.min(maximo, selecionados + delta));
		if (novo != selecionados) {
			selecionados = novo;
			selecaoAjustada = true;
			atualizarControles();
		}
	}

	private boolean podeAlterarSelecao() {
		return testeRecebido && !resultadoAplicado && Boolean.FALSE.equals(sucesso)
				&& !confirmacaoEnviada && mensagemErro.isBlank();
	}

	private void atualizarControles() {
		painelRecrutamento.atualizar();
		if (!mensagemErro.isBlank()) {
			botaoConfirmar.setText("RECRUTAMENTO INDISPONÍVEL");
			botaoConfirmar.setEnabled(false);
		} else if (!testeRecebido) {
			botaoConfirmar.setText("ROLANDO LIDERANÇA...");
			botaoConfirmar.setEnabled(false);
		} else if (resultadoAplicado) {
			botaoConfirmar.setText("CONFIRMAR / VOLTAR AO PORTO");
			botaoConfirmar.setEnabled(true);
		} else if (Boolean.TRUE.equals(sucesso)) {
			botaoConfirmar.setText(confirmacaoEnviada ? "APLICANDO RECRUTAMENTO..."
					: "CONTRATAR TRIPULAÇÃO (0 OURO)");
			botaoConfirmar.setEnabled(!confirmacaoEnviada);
		} else if (Boolean.FALSE.equals(sucesso)) {
			int custo = selecionados * CUSTO_POR_TRIPULANTE;
			botaoConfirmar.setText(selecionados > 0
					? "CONTRATAR TRIPULAÇÃO (" + custo + " OURO)"
					: "CONFIRMAR (0 OURO)");
			botaoConfirmar.setEnabled(!confirmacaoEnviada);
		}
		revalidate();
		repaint();
	}

	String tituloTela() {
		String porto = portoNome == null || portoNome.isBlank() ? "?" : portoNome.toUpperCase(Locale.ROOT);
		return "ESTALEIRO REAL & TAVERNA - PORTO DE " + porto;
	}

	String periciaTeste() {
		return periciaTeste;
	}

	List<DadoUi> dados() {
		return dados;
	}

	int sucessosDados() {
		return sucessosDados;
	}

	int totalDados() {
		return totalDados;
	}

	Boolean sucesso() {
		return sucesso;
	}

	String textoVeredito() {
		if (!mensagemErro.isBlank()) {
			return "ERRO";
		}
		if (!testeRecebido || sucesso == null) {
			return "AGUARDANDO";
		}
		return sucesso ? "SUCESSO" : "FALHA";
	}

	int tripulacaoAtual() {
		return tripulacaoAtual;
	}

	int capacidadeTripulacao() {
		return capacidadeTripulacao;
	}

	int faltantes() {
		return faltantes;
	}

	int selecionados() {
		return selecionados;
	}

	int custoSelecionado() {
		return Boolean.TRUE.equals(sucesso) && !resultadoAplicado ? 0
				: selecionados * CUSTO_POR_TRIPULANTE;
	}

	int contratados() {
		return contratados;
	}

	int custoAplicado() {
		return custoAplicado;
	}

	boolean resultadoAplicado() {
		return resultadoAplicado;
	}

	String efeitoRelatado() {
		return efeitoRelatado;
	}

	boolean podeAlterarSelecaoParaTeste() {
		return podeAlterarSelecao();
	}

	JButton botaoConfirmarTela() {
		return botaoConfirmar;
	}

	JButton botaoFecharTela() {
		return botaoVoltar;
	}

	private static String rotuloPericia(String pericia) {
		return switch (pericia == null ? "" : pericia.trim().toUpperCase(Locale.ROOT)) {
			case "NAVEGACAO" -> "Navegação";
			case "RASTREAR" -> "Rastrear";
			case "LIDERANCA" -> "Liderança";
			case "INFLUENCIA" -> "Influência";
			default -> pericia == null ? "" : pericia;
		};
	}

	private static BufferedImage fundoMapa() {
		if (!fundoMapaCarregado) {
			fundoMapaCarregado = true;
			try (InputStream entrada = TelaRecrutamentoTripulacao.class.getClassLoader()
					.getResourceAsStream(RECURSO_MAPA)) {
				if (entrada != null) {
					fundoMapa = ImageIO.read(entrada);
				}
			} catch (IOException e) {
				LOG.debug("Arte do mapa indisponível para o recrutamento", e);
			}
		}
		return fundoMapa;
	}

	@Override
	protected void paintComponent(Graphics g) {
		Graphics2D g2 = EstiloComercioPorto.preparar(g);
		try {
			BufferedImage arte = fundoMapa();
			if (arte != null) {
				double escala = Math.max(getWidth() / (double) arte.getWidth(),
						getHeight() / (double) arte.getHeight());
				int largura = (int) Math.ceil(arte.getWidth() * escala);
				int altura = (int) Math.ceil(arte.getHeight() * escala);
				g2.drawImage(arte, (getWidth() - largura) / 2, (getHeight() - altura) / 2, largura,
						altura, null);
				g2.setColor(EstiloComercioPorto.cor(0x060F18, 150));
				g2.fillRect(0, 0, getWidth(), getHeight());
			} else {
				EstiloComercioPorto.pintarFundoMadeira(g2, getWidth(), getHeight());
			}
			pintarCabecalho(g2, getWidth());
		} finally {
			g2.dispose();
		}
	}

	private void pintarCabecalho(Graphics2D g2, int largura) {
		EstiloComercioPorto.pintarPlacaTitulo(g2, largura / 2, 10,
				EstiloComercioPorto.textoQueCabe(g2, tituloTela(),
						EstiloComercioPorto.fonte(Font.BOLD, 21f), largura - 100), 21f);
		g2.setColor(EstiloComercioPorto.cor(0x120A05, 150));
		g2.fillRect(0, 58, largura, ALTURA_CABECALHO - 62);
		g2.setColor(EstiloComercioPorto.OURO_ESCURO);
		g2.setStroke(new BasicStroke(1.6f));
		g2.drawLine(0, 58, largura, 58);
		g2.drawLine(0, ALTURA_CABECALHO - 4, largura, ALTURA_CABECALHO - 4);

		int x = 24;
		int y = 76;
		EstiloComercioPorto.desenharRetrato(g2, catalogo, capitaoId, capitaoNome, capitaoNacionalidade, x, y,
				52);
		int textoX = x + 64;
		Font fonteNome = EstiloComercioPorto.fonte(Font.BOLD, 14f);
		g2.setFont(fonteNome);
		g2.setColor(EstiloComercioPorto.CREME);
		String nome = "CAPITÃO " + (capitaoNome == null || capitaoNome.isBlank()
				? "?" : capitaoNome.toUpperCase(Locale.ROOT));
		g2.drawString(EstiloComercioPorto.textoQueCabe(g2, nome, fonteNome, Math.max(160, largura / 2 - textoX)),
				textoX, y + 18);
		Font fonteNavio = EstiloComercioPorto.fonte(Font.PLAIN, 12f);
		g2.setFont(fonteNavio);
		g2.setColor(new Color(0xD9C9A4));
		g2.drawString(EstiloComercioPorto.textoQueCabe(g2,
				navioRotulo == null || navioRotulo.isBlank() ? "Sem embarcação" : navioRotulo,
				fonteNavio, Math.max(160, largura / 2 - textoX)), textoX, y + 38);

		int bloco = Math.min(210, Math.max(150, largura / 5));
		desenharEstatistica(g2, largura - 24 - bloco * 2, bloco, "OURO DISPONÍVEL",
				EstiloComercioPorto.numero(ouro), 0);
		desenharEstatistica(g2, largura - 24 - bloco, bloco, "AÇÕES RESTANTES",
				acoesRestantes + " / " + ACOES_POR_TURNO, 1);
	}

	private void desenharEstatistica(Graphics2D g2, int x, int largura, String rotulo, String valor,
			int tipoIcone) {
		int centroX = x + largura / 2;
		Font fonteRotulo = EstiloComercioPorto.fonteSans(Font.BOLD, 9f);
		g2.setFont(fonteRotulo);
		g2.setColor(new Color(0xD8C9A8));
		EstiloComercioPorto.textoCentralizado(g2,
				EstiloComercioPorto.textoQueCabe(g2, rotulo, fonteRotulo, largura - 6), centroX, 82);
		Font fonteValor = EstiloComercioPorto.fonte(Font.BOLD, 17f);
		g2.setFont(fonteValor);
		String valorVisivel = EstiloComercioPorto.textoQueCabe(g2, valor, fonteValor, largura - 28);
		int larguraValor = g2.getFontMetrics().stringWidth(valorVisivel);
		int inicio = centroX - (larguraValor + 20) / 2;
		int iconeY = 102;
		if (tipoIcone == 0) {
			EstiloComercioPorto.desenharMoeda(g2, inicio + 7, iconeY, 7);
		} else {
			EstiloComercioPorto.desenharAncora(g2, inicio + 7, iconeY, 15);
		}
		g2.setFont(fonteValor);
		g2.setColor(EstiloComercioPorto.OURO_CLARO);
		g2.drawString(valorVisivel, inicio + 20, iconeY + 6);
	}

	private static void pintarPlacaSecao(Graphics2D g2, int centroX, int y, String texto, int largura) {
		int larguraPlaca = Math.min(largura, Math.max(160, texto.length() * 9 + 60));
		RoundRectangle2D placa = new RoundRectangle2D.Double(centroX - larguraPlaca / 2.0, y, larguraPlaca, 32,
				12, 12);
		g2.setColor(new Color(0, 0, 0, 100));
		g2.fill(new RoundRectangle2D.Double(centroX - larguraPlaca / 2.0 + 2, y + 3, larguraPlaca, 32, 12, 12));
		g2.setPaint(new GradientPaint(0, y, new Color(0x4B301B), 0, y + 32, new Color(0x24150C)));
		g2.fill(placa);
		g2.setColor(EstiloComercioPorto.OURO);
		g2.setStroke(new BasicStroke(1.8f));
		g2.draw(placa);
		Font fonte = EstiloComercioPorto.fonte(Font.BOLD, 14f);
		g2.setFont(fonte);
		g2.setColor(EstiloComercioPorto.CREME);
		EstiloComercioPorto.textoCentralizado(g2,
				EstiloComercioPorto.textoQueCabe(g2, texto, fonte, larguraPlaca - 20), centroX, y + 21);
	}

	private final class PainelAtividade extends JPanel {

		private static final long serialVersionUID = 1L;

		@Override
		protected void paintComponent(Graphics g) {
			Graphics2D g2 = EstiloComercioPorto.preparar(g);
			try {
				int w = getWidth();
				int h = getHeight();
				RoundRectangle2D forma = new RoundRectangle2D.Double(2, 2, w - 4, h - 4, 20, 20);
				g2.setColor(new Color(0, 0, 0, 120));
				g2.fill(new RoundRectangle2D.Double(6, 8, w - 4, h - 4, 20, 20));
				g2.setPaint(new GradientPaint(0, 0, new Color(0x3C2615), 0, h, new Color(0x1B1008)));
				g2.fill(forma);
				g2.setColor(EstiloComercioPorto.OURO_ESCURO);
				g2.setStroke(new BasicStroke(2.4f));
				g2.draw(forma);
				g2.setColor(EstiloComercioPorto.cor(0xF7E3A1, 130));
				g2.setStroke(new BasicStroke(1f));
				g2.draw(new RoundRectangle2D.Double(8, 8, w - 16, h - 16, 14, 14));
				pintarPlacaSecao(g2, w / 2, 6, "ATIVIDADE PORTUÁRIA: RECRUTAR TRIPULAÇÃO", Math.max(280, w - 90));
			} finally {
				g2.dispose();
			}
		}
	}

	private final class PainelTeste extends JPanel {

		private static final long serialVersionUID = 1L;

		PainelTeste() {
			setOpaque(false);
		}

		@Override
		protected void paintComponent(Graphics g) {
			Graphics2D g2 = EstiloComercioPorto.preparar(g);
			try {
				int w = getWidth();
				int h = getHeight();
				EstiloComercioPorto.pintarCartaoPergaminho(g2, w, h);
				pintarPlacaSecao(g2, w / 2, 12, "TESTE DE PERÍCIA: " + periciaTeste.toUpperCase(Locale.ROOT),
						w - 44);
				int margem = 22;
				int topoMesa = 68;
				int alturaMesa = Math.max(150, (int) (h * 0.54));
				RoundRectangle2D mesa = new RoundRectangle2D.Double(margem, topoMesa, w - margem * 2,
						alturaMesa, 14, 14);
				g2.setPaint(new GradientPaint(0, topoMesa, new Color(0x2F6A45), 0, topoMesa + alturaMesa,
						new Color(0x183B27)));
				g2.fill(mesa);
				g2.setColor(new Color(0x1A1008));
				g2.setStroke(new BasicStroke(7f));
				g2.draw(mesa);
				g2.setColor(new Color(0xB58A3C));
				g2.setStroke(new BasicStroke(1.4f));
				g2.draw(new RoundRectangle2D.Double(margem + 4, topoMesa + 4, w - margem * 2 - 8,
						alturaMesa - 8, 10, 10));

				Font fonteTitulo = EstiloComercioPorto.fonte(Font.BOLD, 20f);
				g2.setFont(fonteTitulo);
				g2.setColor(new Color(0xF4ECD8));
				EstiloComercioPorto.textoCentralizado(g2, periciaTeste, w / 2, topoMesa + 34);

				if (!mensagemErro.isBlank()) {
					g2.setFont(EstiloComercioPorto.fonteSans(Font.BOLD, 12f));
					g2.setColor(new Color(0xF0B8A8));
					EstiloComercioPorto.textoCentralizado(g2, "Sem resultado de dados para exibir.", w / 2,
							topoMesa + alturaMesa / 2);
				} else if (!testeRecebido) {
					g2.setFont(EstiloComercioPorto.fonteSans(Font.ITALIC, 13f));
					g2.setColor(new Color(0xD8C9A8));
					EstiloComercioPorto.textoCentralizado(g2, "Rolando os dados...", w / 2,
							topoMesa + alturaMesa / 2);
				} else if (dados.isEmpty()) {
					g2.setFont(EstiloComercioPorto.fonteSans(Font.PLAIN, 12.5f));
					g2.setColor(new Color(0xE2D3B2));
					EstiloComercioPorto.textoCentralizado(g2,
							"Nenhum teste era exigido neste porto (efeito local).", w / 2,
							topoMesa + alturaMesa / 2);
				} else {
					int n = dados.size();
					int espaco = n > 5 ? 5 : 10;
					int disponivel = Math.max(40, w - margem * 2 - 36 - (n - 1) * espaco);
					int lado = Math.max(26, Math.min(66, disponivel / n));
					int larguraTotal = n * lado + (n - 1) * espaco;
					int x = (w - larguraTotal) / 2;
					int yDado = topoMesa + Math.max(48, (alturaMesa - lado) / 2 - 18);
					for (DadoUi dado : dados) {
						desenharDado(g2, x, yDado, lado, dado);
						x += lado + espaco;
					}
					int yResumo = Math.min(topoMesa + alturaMesa - 38, yDado + lado + 46);
					g2.setFont(EstiloComercioPorto.fonteSans(Font.BOLD, 12f));
					g2.setColor(new Color(0xF4EAD2));
					String plural = sucessosDados == 1 ? "Sucesso" : "Sucessos";
					EstiloComercioPorto.textoCentralizado(g2,
							sucessosDados + " " + plural + " de " + totalDados + " dados rolados.",
							w / 2, yResumo);
					g2.setFont(EstiloComercioPorto.fonteSans(Font.BOLD, 11.5f));
					g2.setColor(Boolean.TRUE.equals(sucesso) ? new Color(0xBDF2CF)
							: new Color(0xF2C1B4));
					EstiloComercioPorto.textoCentralizado(g2,
							Boolean.TRUE.equals(sucesso) ? "O teste foi bem-sucedido!" : "O teste falhou!",
							w / 2, yResumo + 18);
				}

				int y = topoMesa + alturaMesa + 30;
				g2.setFont(EstiloComercioPorto.fonteSans(Font.PLAIN, 12f));
				g2.setColor(EstiloComercioPorto.TINTA);
				List<String> notas = quebrarTexto(g2,
						"Se o teste falhar, a Tripulação poderá ser recrutada por 2 em Ouro cada.",
						w - margem * 2);
				for (String linha : notas) {
					if (y > h - 16) {
						break;
					}
					EstiloComercioPorto.textoCentralizado(g2, linha, w / 2, y);
					y += 17;
				}
			} finally {
				g2.dispose();
			}
		}
	}

	private final class PainelRecrutamento extends JPanel {

		private static final long serialVersionUID = 1L;
		private final EstiloComercioPorto.BotaoPorto botaoMenos = new EstiloComercioPorto.BotaoPorto("−",
				false, true);
		private final EstiloComercioPorto.BotaoPorto botaoMais = new EstiloComercioPorto.BotaoPorto("+",
				false, true);
		private final JLabel valorLabel = new JLabel("0", SwingConstants.CENTER);

		PainelRecrutamento() {
			setOpaque(false);
			setLayout(null);
			botaoMenos.setName("diminuirTripulantes");
			botaoMais.setName("aumentarTripulantes");
			valorLabel.setName("tripulantesSelecionados");
			valorLabel.setFont(EstiloComercioPorto.fonte(Font.BOLD, 16f));
			valorLabel.setForeground(EstiloComercioPorto.TINTA);
			botaoMenos.addActionListener(evento -> alterarSelecao(-1));
			botaoMais.addActionListener(evento -> alterarSelecao(1));
			add(botaoMenos);
			add(valorLabel);
			add(botaoMais);
		}

		void atualizar() {
			valorLabel.setText(String.valueOf(selecionados));
			boolean pode = podeAlterarSelecao();
			int maximo = Math.min(faltantes, ouro / CUSTO_POR_TRIPULANTE);
			botaoMenos.setEnabled(pode && selecionados > 0);
			botaoMais.setEnabled(pode && selecionados < maximo);
			revalidate();
			repaint();
		}

		@Override
		public void doLayout() {
			int w = getWidth();
			int stepperY = 142;
			int botaoLargura = 30;
			int botaoAltura = 28;
			int direita = w - 28;
			botaoMais.setBounds(direita - botaoLargura, stepperY, botaoLargura, botaoAltura);
			valorLabel.setBounds(botaoMais.getX() - 48, stepperY, 44, botaoAltura);
			botaoMenos.setBounds(valorLabel.getX() - botaoLargura - 2, stepperY, botaoLargura, botaoAltura);
		}

		@Override
		protected void paintComponent(Graphics g) {
			Graphics2D g2 = EstiloComercioPorto.preparar(g);
			try {
				int w = getWidth();
				int h = getHeight();
				EstiloComercioPorto.pintarCartaoPergaminho(g2, w, h);
				pintarPlacaSecao(g2, w / 2, 12, "RECRUTAMENTO NA TAVERNA", w - 44);
				int margem = 28;
				int y = 78;
				Font fonteAtual = EstiloComercioPorto.fonte(Font.BOLD, 14f);
				g2.setFont(fonteAtual);
				g2.setColor(EstiloComercioPorto.TINTA);
				String atual = "Tripulação Atual: " + tripulacaoAtual + " / " + capacidadeTripulacao;
				g2.drawString(EstiloComercioPorto.textoQueCabe(g2, atual, fonteAtual, w - margem * 2), margem, y);
				int larguraAtual = g2.getFontMetrics().stringWidth(atual);
				desenharIconesTripulacao(g2, margem + larguraAtual + 14, y - 14,
						Math.min(12, Math.max(capacidadeTripulacao, tripulacaoAtual)),
						w - margem * 2 - larguraAtual - 20);
				g2.setColor(corTintaSuave());
				g2.setStroke(new BasicStroke(1.2f));
				g2.drawLine(margem, 104, w - margem, 104);

				Font fonteStepper = EstiloComercioPorto.fonteSans(Font.BOLD, 12.5f);
				g2.setFont(fonteStepper);
				g2.setColor(EstiloComercioPorto.TINTA);
				g2.drawString(EstiloComercioPorto.textoQueCabe(g2, "Recrutar marinheiros adicionais:",
						fonteStepper, w - margem - 150), margem, 165);

				RoundRectangle2D caixaValor = new RoundRectangle2D.Double(valorLabel.getX(), valorLabel.getY(),
						valorLabel.getWidth(), valorLabel.getHeight(), 8, 8);
				g2.setColor(new Color(0xF7EBD0));
				g2.fill(caixaValor);
				g2.setColor(new Color(0x8A6A34));
				g2.setStroke(new BasicStroke(1.4f));
				g2.draw(caixaValor);

				int custo = Boolean.TRUE.equals(sucesso) ? 0 : selecionados * CUSTO_POR_TRIPULANTE;
				String custoTexto = Boolean.TRUE.equals(sucesso)
						? "Custo: 0 Ouro (sucesso no teste de Liderança)"
						: "Custo: 2 Ouro por tripulante (Total: " + custo + " Ouro)";
				Font fonteCusto = EstiloComercioPorto.fonteSans(Font.PLAIN, 12f);
				g2.setFont(fonteCusto);
				g2.setColor(EstiloComercioPorto.TINTA);
				EstiloComercioPorto.textoCentralizado(g2,
						EstiloComercioPorto.textoQueCabe(g2, custoTexto, fonteCusto, w - margem * 2),
						w / 2, 198);

				desenharRetratos(g2, w, 226, Math.min(118, Math.max(80, h - 340)));

				int yTexto = Math.min(h - 52, 344);
				Font fonteAlvo = EstiloComercioPorto.fonte(Font.BOLD, 12.5f);
				g2.setFont(fonteAlvo);
				g2.setColor(EstiloComercioPorto.TINTA);
				String alvo = Boolean.TRUE.equals(sucesso)
						? "Completar tripulação até o limite da embarcação (+"
								+ (faltantes > 0 ? faltantes : contratados) + " Marinheiros)"
						: "Contratar até " + Math.min(faltantes, ouro / CUSTO_POR_TRIPULANTE)
								+ " marinheiro(s) por 2 Ouro cada";
				EstiloComercioPorto.textoCentralizado(g2,
						EstiloComercioPorto.textoQueCabe(g2, alvo, fonteAlvo, w - margem * 2),
						w / 2, yTexto);
				if (!efeitoRelatado.isBlank()) {
					Font fonteEfeito = EstiloComercioPorto.fonteSans(Font.BOLD, 11f);
					g2.setFont(fonteEfeito);
					g2.setColor(new Color(0x2E6B4A));
					EstiloComercioPorto.textoCentralizado(g2,
							EstiloComercioPorto.textoQueCabe(g2, efeitoRelatado, fonteEfeito, w - margem * 2),
							w / 2, yTexto + 20);
				}
				if (!mensagemErro.isBlank()) {
					Font fonteErro = EstiloComercioPorto.fonteSans(Font.BOLD, 11f);
					g2.setFont(fonteErro);
					g2.setColor(new Color(0x9B2C1F));
					EstiloComercioPorto.textoCentralizado(g2,
							EstiloComercioPorto.textoQueCabe(g2, mensagemErro, fonteErro, w - margem * 2),
							w / 2, yTexto + 20);
				}
			} finally {
				g2.dispose();
			}
		}

		private Color corTintaSuave() {
			return new Color(0x8A6A34);
		}

		private void desenharIconesTripulacao(Graphics2D g2, int x, int y, int total, int larguraMax) {
			if (total <= 0) {
				return;
			}
			int tamanho = 18;
			int espaco = 4;
			int fim = Math.min(total, Math.max(0, (larguraMax + espaco) / (tamanho + espaco)));
			for (int i = 0; i < fim; i++) {
				int px = x + i * (tamanho + espaco);
				RoundRectangle2D caixa = new RoundRectangle2D.Double(px, y, tamanho, tamanho, 5, 5);
				boolean ocupado = i < tripulacaoAtual;
				g2.setColor(ocupado ? new Color(0x8A6A34) : new Color(0xD9C7A0));
				g2.fill(caixa);
				g2.setColor(ocupado ? new Color(0x3A2412) : new Color(0x9C8558));
				g2.setStroke(new BasicStroke(1.1f));
				g2.draw(caixa);
				g2.setColor(ocupado ? new Color(0xF4E6C4) : new Color(0xB59C70));
				g2.fill(new Ellipse2D.Double(px + tamanho * 0.36, y + 3, tamanho * 0.28, tamanho * 0.28));
				g2.fill(new RoundRectangle2D.Double(px + tamanho * 0.24, y + tamanho * 0.55,
						tamanho * 0.52, tamanho * 0.34, 4, 4));
			}
		}

		private void desenharRetratos(Graphics2D g2, int w, int y, int altura) {
			int largura = 88;
			int espaco = 12;
			int total = largura * 2 + espaco;
			int x = (w - total) / 2;
			for (int i = 0; i < 2; i++) {
				int px = x + i * (largura + espaco);
				RoundRectangle2D moldura = new RoundRectangle2D.Double(px, y, largura, altura, 6, 6);
				g2.setPaint(new GradientPaint(px, y, new Color(0x4A2E1B), px + largura, y + altura,
						new Color(0x24140A)));
				g2.fill(moldura);
				g2.setColor(new Color(0x8A6A34));
				g2.setStroke(new BasicStroke(2f));
				g2.draw(moldura);
				Color pele = i == 0 ? new Color(0xD9A878) : new Color(0xC48E60);
				Color roupa = i == 0 ? new Color(0x7A4A2A) : new Color(0x3E5C66);
				g2.setColor(roupa);
				g2.fill(new Ellipse2D.Double(px + largura * 0.16, y + altura * 0.56, largura * 0.68,
						altura * 0.46));
				g2.setColor(pele);
				g2.fill(new Ellipse2D.Double(px + largura * 0.30, y + altura * 0.24, largura * 0.40,
						altura * 0.30));
				g2.setColor(new Color(0x2A1808));
				g2.fill(new RoundRectangle2D.Double(px + largura * 0.24, y + altura * 0.17, largura * 0.52,
						altura * 0.14, 8, 8));
				g2.setColor(EstiloComercioPorto.cor(0x120A05, 120));
				g2.setStroke(new BasicStroke(1f));
				g2.drawLine(px + 8, y + altura - 8, px + largura - 8, y + altura - 8);
			}
		}
	}

	private static void desenharDado(Graphics2D g2, int x, int y, int lado, DadoUi dado) {
		Graphics2D g = (Graphics2D) g2.create();
		try {
			boolean ok = dado.sucesso();
			if (ok) {
				g.setColor(EstiloComercioPorto.cor(0x5FE39A, 90));
				g.fill(new RoundRectangle2D.Double(x - 5, y - 5, lado + 10, lado + 10, 16, 16));
			}
			RoundRectangle2D forma = new RoundRectangle2D.Double(x, y, lado, lado, lado * 0.18, lado * 0.18);
			g.setPaint(new GradientPaint(x, y, ok ? new Color(0xEAFFEF) : new Color(0xF6ECD2), x + lado,
					y + lado, ok ? new Color(0xB9E8C8) : new Color(0xD8C49A)));
			g.fill(forma);
			g.setColor(ok ? new Color(0x2E7D4F) : new Color(0x8A6A34));
			g.setStroke(new BasicStroke(2f));
			g.draw(forma);
			if (ok) {
				desenharCaveira(g, x + lado / 2.0, y + lado / 2.0, lado * 0.29);
			} else {
				desenharPips(g, x, y, lado, dado.pips());
			}
			g.setFont(EstiloComercioPorto.fonteSans(Font.BOLD, 10.5f));
			FontMetrics fm = g.getFontMetrics();
			String rotulo = dado.rotulo();
			g.setColor(ok ? new Color(0x8FE3C0) : new Color(0xE0B45C));
			g.drawString(rotulo, x + (lado - fm.stringWidth(rotulo)) / 2, y + lado + 17);
		} finally {
			g.dispose();
		}
	}

	private static void desenharPips(Graphics2D g, int x, int y, int lado, int pips) {
		double cx = x + lado / 2.0;
		double cy = y + lado / 2.0;
		double r = Math.max(2.2, lado * 0.075);
		double d = lado * 0.24;
		double[][] pontos = switch (pips) {
			case 1 -> new double[][] { { cx, cy } };
			case 2 -> new double[][] { { cx - d, cy - d }, { cx + d, cy + d } };
			case 3 -> new double[][] { { cx - d, cy - d }, { cx, cy }, { cx + d, cy + d } };
			default -> new double[][] { { cx - d, cy - d }, { cx + d, cy - d },
					{ cx - d, cy + d }, { cx + d, cy + d } };
		};
		g.setColor(new Color(0x3A2412));
		for (double[] ponto : pontos) {
			g.fill(new Ellipse2D.Double(ponto[0] - r, ponto[1] - r, r * 2, r * 2));
		}
	}

	private static void desenharCaveira(Graphics2D g, double cx, double cy, double r) {
		g.setColor(new Color(0x2A1808));
		g.fill(new Ellipse2D.Double(cx - r, cy - r * 1.05, r * 2, r * 1.8));
		g.fill(new RoundRectangle2D.Double(cx - r * 0.58, cy + r * 0.35, r * 1.16, r * 0.8,
				r * 0.3, r * 0.3));
		g.setColor(new Color(0xEAFFEF));
		g.fill(new Ellipse2D.Double(cx - r * 0.58, cy - r * 0.35, r * 0.42, r * 0.52));
		g.fill(new Ellipse2D.Double(cx + r * 0.16, cy - r * 0.35, r * 0.42, r * 0.52));
		Path2D nariz = new Path2D.Double();
		nariz.moveTo(cx, cy + r * 0.02);
		nariz.lineTo(cx - r * 0.14, cy + r * 0.28);
		nariz.lineTo(cx + r * 0.14, cy + r * 0.28);
		nariz.closePath();
		g.fill(nariz);
		g.setColor(new Color(0x2A1808));
		g.setStroke(new BasicStroke(1.2f));
		for (int i = -1; i <= 1; i++) {
			double tx = cx + i * r * 0.28;
			g.drawLine((int) Math.round(tx), (int) Math.round(cy + r * 0.55),
					(int) Math.round(tx), (int) Math.round(cy + r * 1.05));
		}
	}

	private static List<String> quebrarTexto(Graphics2D g2, String texto, int larguraMax) {
		List<String> linhas = new ArrayList<>();
		String valor = texto == null ? "" : texto.replace('\n', ' ').trim();
		if (valor.isEmpty()) {
			return linhas;
		}
		FontMetrics fm = g2.getFontMetrics();
		for (String palavra : valor.split("\\s+")) {
			if (linhas.isEmpty()) {
				linhas.add(palavra);
				continue;
			}
			String ultima = linhas.get(linhas.size() - 1);
			if (fm.stringWidth(ultima + " " + palavra) <= larguraMax) {
				linhas.set(linhas.size() - 1, ultima + " " + palavra);
			} else {
				linhas.add(palavra);
			}
		}
		return linhas;
	}
}
