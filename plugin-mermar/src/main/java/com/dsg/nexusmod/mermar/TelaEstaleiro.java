package com.dsg.nexusmod.mermar;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.json.JsonString;
import com.dsg.nexusmod.json.JsonValue;
import com.dsg.nexusmod.mermar.dominio.AcaoPorto;
import com.dsg.nexusmod.mermar.dominio.ArmasEspeciais;
import com.dsg.nexusmod.mermar.dominio.Carta;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.dominio.HabilidadeCapitao;
import com.dsg.nexusmod.mermar.dominio.LocalImpacto;
import com.dsg.nexusmod.mermar.dominio.Navio;
import com.dsg.nexusmod.mermar.dominio.NaviosIniciais;
import com.dsg.nexusmod.mermar.dominio.Partida;
import com.dsg.nexusmod.mermar.dominio.PoliticaTrocaNavio;
import com.dsg.nexusmod.mermar.dominio.TipoCarta;
import com.dsg.nexusmod.mermar.dominio.TipoModificacao;
import com.dsg.nexusmod.mermar.dominio.TipoNavio;
import com.dsg.nexusmod.mermar.rede.BarramentoRede;

/**
 * Tela dedicada do estaleiro no porto. Segue o visual das telas de comércio
 * (madeira, pergaminho e fichas recortadas das folhas de arte) e permite
 * reparar danos, comprar embarcação, instalar modificações e negociar armas
 * especiais. Cada serviço é enviado ao servidor ao clicar no respectivo botão
 * e a tela permanece aberta para os demais serviços da mesma ação de porto.
 */
final class TelaEstaleiro extends TelaComercioPorto {

	private static final long serialVersionUID = 1L;
	private static final int CUSTO_REPARO_POR_PONTO = 2;
	private static final int CUSTO_MODIFICACAO_PADRAO = 3;
	private static final int CUSTO_COMPRA_ARMA = 3;
	private static final int VALOR_VENDA_ARMA = 1;
	private static final int LIMITE_MODIFICACOES = TipoModificacao.LIMITE_POR_EMBARCACAO;
	private static final List<LocalImpacto> LOCAIS_REPARO = List.of(
			LocalImpacto.CASCO, LocalImpacto.MASTROS, LocalImpacto.CARGA, LocalImpacto.CANHOES);
	private static final List<TipoNavio> NAVIOS_COMPRAVEIS = List.of(
			TipoNavio.ESCUNA, TipoNavio.CARAVELA, TipoNavio.FRAGATA, TipoNavio.GALEAO);

	private final Map<LocalImpacto, CartaoReparo> cartoesReparo = new EnumMap<>(LocalImpacto.class);
	private final Map<TipoModificacao, CartaoModificacao> cartoesModificacao = new EnumMap<>(TipoModificacao.class);
	private final Map<TipoNavio, CartaoNavio> cartoesNavio = new EnumMap<>(TipoNavio.class);
	private final Map<ArmasEspeciais.Tipo, CartaoArma> cartoesArma = new EnumMap<>(ArmasEspeciais.Tipo.class);
	private final Map<TipoNavio, Navio> modelosNavio = new EnumMap<>(TipoNavio.class);
	private final Map<String, Carta> cartasArmaPorId = new HashMap<>();
	private final Map<ArmasEspeciais.Tipo, String> idCompraArma = new EnumMap<>(ArmasEspeciais.Tipo.class);
	private final PainelResumoNavio painelResumoNavio = new PainelResumoNavio();

	private String navioTipo = "";
	private int navioRigidez;
	private int navioCarga;
	private int navioTripulacao;
	private int navioCanhoes;
	private int navioManobrabilidade;
	private final Map<LocalImpacto, Integer> danos = new EnumMap<>(LocalImpacto.class);
	private final Map<LocalImpacto, Integer> maxDanos = new EnumMap<>(LocalImpacto.class);
	private final Set<TipoModificacao> modificacoes = EnumSet.noneOf(TipoModificacao.class);
	private List<String> armasEspeciais = List.of();
	private boolean cascoReforcadoUsado;
	private TipoModificacao modificacaoDoPorto;
	private boolean modificacaoDoPortoRevelada;
	private int corJogador;
	private int custoModificacao = CUSTO_MODIFICACAO_PADRAO;
	private int custoReativacaoCasco = TipoModificacao.CUSTO_REATIVACAO_CASCO;
	private int pontosGratuitosReparo;
	private int valorVendaNavioAtual;

	TelaEstaleiro(Catalogo catalogo, Enviador enviador, BarramentoRede barramento, Runnable aoVoltar) {
		super(catalogo, enviador, barramento, aoVoltar, "SAIR DO ESTALEIRO");
		botaoVoltar.setText("SAIR DO ESTALEIRO");
		botaoVoltar.setName("sairEstaleiro");
		botaoVoltar.setToolTipText("Volta ao tabuleiro");
		feedbackLabel.setText("Cada serviço do estaleiro pode ser usado uma vez por ação de porto.");
		prepararCatalogos();

		JPanel colunas = new JPanel(new GridLayout(1, 3, 8, 0));
		colunas.setOpaque(false);
		colunas.add(criarSecaoReparos());
		colunas.add(criarSecaoModificacoes());
		colunas.add(criarSecaoNavios());

		JPanel centro = new JPanel(new BorderLayout(0, 8));
		centro.setOpaque(false);
		centro.add(colunas, BorderLayout.CENTER);
		centro.add(criarSecaoArmas(), BorderLayout.SOUTH);
		definirCentro(centro);

		JPanel rodape = new JPanel(new BorderLayout(16, 0));
		rodape.setOpaque(false);
		rodape.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
		painelResumoNavio.setPreferredSize(new Dimension(700, 64));
		rodape.add(painelResumoNavio, BorderLayout.CENTER);
		JPanel botoes = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 14));
		botoes.setOpaque(false);
		botoes.add(botaoVoltar);
		rodape.add(botoes, BorderLayout.EAST);
		definirRodape(rodape);
	}

	private void prepararCatalogos() {
		for (TipoNavio tipo : NAVIOS_COMPRAVEIS) {
			Navio modelo = catalogo.navioPorTipo(tipo).orElse(null);
			if (modelo == null) {
				try {
					modelo = NaviosIniciais.criarDoTipo("MODELO-" + tipo.name(), tipo);
				} catch (RuntimeException e) {
					modelo = null;
				}
			}
			if (modelo != null) {
				modelosNavio.put(tipo, modelo);
			}
		}
		for (Carta carta : catalogo.cartas(TipoCarta.ARMA_ESPECIAL)) {
			cartasArmaPorId.put(carta.id(), carta);
			ArmasEspeciais.classificarEstruturado(carta).ifPresent(tipo ->
					idCompraArma.putIfAbsent(tipo, carta.id()));
		}
	}

	private JPanel criarSecaoReparos() {
		JPanel cartoes = new JPanel();
		cartoes.setOpaque(false);
		cartoes.setLayout(new BoxLayout(cartoes, BoxLayout.Y_AXIS));
		cartoes.setBorder(BorderFactory.createEmptyBorder(2, 2, 4, 2));
		boolean primeiro = true;
		for (LocalImpacto local : LOCAIS_REPARO) {
			if (!primeiro) {
				cartoes.add(Box.createVerticalStrut(5));
			}
			primeiro = false;
			CartaoReparo cartao = new CartaoReparo(local);
			cartoesReparo.put(local, cartao);
			cartoes.add(cartao);
		}
		return new SecaoEstaleiro("REPAROS E MANUTENÇÃO", rolagem(cartoes));
	}

	private JPanel criarSecaoModificacoes() {
		JPanel cartoes = new JPanel();
		cartoes.setOpaque(false);
		cartoes.setLayout(new BoxLayout(cartoes, BoxLayout.Y_AXIS));
		cartoes.setBorder(BorderFactory.createEmptyBorder(2, 2, 4, 2));
		boolean primeiro = true;
		for (TipoModificacao tipo : TipoModificacao.values()) {
			if (!primeiro) {
				cartoes.add(Box.createVerticalStrut(4));
			}
			primeiro = false;
			CartaoModificacao cartao = new CartaoModificacao(tipo);
			cartoesModificacao.put(tipo, cartao);
			cartoes.add(cartao);
		}
		return new SecaoEstaleiro("MODIFICAÇÕES DO NAVIO", rolagem(cartoes));
	}

	private JPanel criarSecaoNavios() {
		JPanel cartoes = new JPanel();
		cartoes.setOpaque(false);
		cartoes.setLayout(new BoxLayout(cartoes, BoxLayout.Y_AXIS));
		cartoes.setBorder(BorderFactory.createEmptyBorder(2, 2, 4, 2));
		boolean primeiro = true;
		for (TipoNavio tipo : NAVIOS_COMPRAVEIS) {
			if (!primeiro) {
				cartoes.add(Box.createVerticalStrut(5));
			}
			primeiro = false;
			CartaoNavio cartao = new CartaoNavio(tipo);
			cartoesNavio.put(tipo, cartao);
			cartoes.add(cartao);
		}
		return new SecaoEstaleiro("COMPRAR EMBARCAÇÃO", rolagem(cartoes));
	}

	private JPanel criarSecaoArmas() {
		JPanel cartoes = new JPanel(new GridLayout(1, 3, 8, 0));
		cartoes.setOpaque(false);
		for (ArmasEspeciais.Tipo tipo : ArmasEspeciais.Tipo.values()) {
			CartaoArma cartao = new CartaoArma(tipo);
			cartoesArma.put(tipo, cartao);
			cartoes.add(cartao);
		}
		SecaoEstaleiro secao = new SecaoEstaleiro("ARMAS ESPECIAIS", cartoes);
		secao.setPreferredSize(new Dimension(0, 118));
		return secao;
	}

	private static JScrollPane rolagem(Component conteudo) {
		JScrollPane rolagem = new JScrollPane(conteudo);
		rolagem.setBorder(null);
		rolagem.setOpaque(false);
		rolagem.getViewport().setOpaque(false);
		rolagem.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		rolagem.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
		rolagem.getVerticalScrollBar().setUnitIncrement(16);
		return rolagem;
	}

	@Override
	protected boolean ehTelaCompra() {
		return false;
	}

	@Override
	protected String textoLegenda() {
		return "Reparos custam 2 Ouro por ponto  •  Cada serviço pode ser usado uma vez por ação de porto";
	}

	@Override
	String statusRodape() {
		return "Estaleiro no porto — use os serviços ou saia para voltar ao tabuleiro.";
	}

	@Override
	protected String motivoIndisponivel() {
		if (enviador == null) {
			return "Sem conexão ativa para enviar comandos.";
		}
		boolean acaoPortoAberta = !portoPrivado.getString("porto").orElse("").isBlank();
		if (acaoPortoAberta && !encerrada && !meuId.isBlank() && !decisaoPendente && emPorto
				&& meuId.equals(jogadorAtivo)) {
			return "";
		}
		return super.motivoIndisponivel();
	}

	@Override
	protected void aoAtualizar() {
		JsonObject navio = recursos.getObject("navio").orElse(JsonObject.empty());
		navioTipo = navio.getString("tipo").orElse("");
		navioRigidez = inteiro(navio, "rigidez");
		navioCarga = inteiro(navio, "carga");
		navioTripulacao = inteiro(navio, "tripulacao");
		navioCanhoes = inteiro(navio, "canhoes");
		navioManobrabilidade = inteiro(navio, "manobrabilidade");

		danos.clear();
		danos.putAll(lerDanos(recursos.getObject("danos").orElse(JsonObject.empty())));
		maxDanos.clear();
		maxDanos.putAll(lerDanos(recursos.getObject("locaisImpacto").orElse(JsonObject.empty())));
		for (LocalImpacto local : LocalImpacto.values()) {
			maxDanos.computeIfAbsent(local, chave -> 0);
			danos.computeIfAbsent(local, chave -> 0);
			if (maxDanos.get(local) <= 0) {
				maxDanos.put(local, valorInicialEstimado(local));
			}
		}
		modificacoes.clear();
		modificacoes.addAll(lerModificacoes(recursos));
		armasEspeciais = lerArmas(recursos);
		cascoReforcadoUsado = recursos.getBoolean("cascoReforcadoUsado").orElse(false);
		lerModificacaoDoPorto();
		custoModificacao = calcularCustoModificacao();
		custoReativacaoCasco = parametroModificacaoInteiro(TipoModificacao.CASCO_REFORCADO,
				"custo-reativacao", TipoModificacao.CUSTO_REATIVACAO_CASCO);
		pontosGratuitosReparo = calcularPontosGratuitosReparo();
		corJogador = ArtesMermar.corJogador(publica, meuId);
		valorVendaNavioAtual = calcularValorVendaNavioAtual();

		atualizarCartoes();
		painelResumoNavio.repaint();
		revalidate();
		repaint();
	}

	@Override
	protected boolean aoResultadoAplicado(JsonObject resultado) {
		return false;
	}

	@Override
	protected void confirmar() {
		// Os serviços são enviados diretamente pelos botões de cada cartão.
	}

	private void atualizarCartoes() {
		for (CartaoReparo cartao : cartoesReparo.values()) {
			cartao.atualizarEstado();
		}
		for (CartaoModificacao cartao : cartoesModificacao.values()) {
			cartao.atualizarEstado();
		}
		for (CartaoNavio cartao : cartoesNavio.values()) {
			cartao.atualizarEstado();
		}
		for (CartaoArma cartao : cartoesArma.values()) {
			cartao.atualizarEstado();
		}
	}

	private void lerModificacaoDoPorto() {
		modificacaoDoPorto = null;
		modificacaoDoPortoRevelada = false;
		JsonObject mesa = publica.getObject("tabuleiro").orElse(publica);
		for (JsonValue valor : mesa.getArray("portos").orElse(JsonArray.empty()).values()) {
			if (!(valor instanceof JsonObject porto) || !portoId.equals(porto.getString("id").orElse(""))) {
				continue;
			}
			JsonObject modificacao = porto.getObject("modificacao").orElse(JsonObject.empty());
			modificacaoDoPortoRevelada = modificacao.getBoolean("revelada").orElse(false);
			String tipoPorto = modificacao.getString("modificacao").orElse("");
			if (modificacaoDoPortoRevelada && !tipoPorto.isBlank()) {
				try {
					modificacaoDoPorto = TipoModificacao.valueOf(tipoPorto.toUpperCase(Locale.ROOT));
				} catch (IllegalArgumentException ignorado) {
					modificacaoDoPorto = null;
				}
			}
			break;
		}
	}

	private Map<LocalImpacto, Integer> lerDanos(JsonObject objeto) {
		Map<LocalImpacto, Integer> lidos = new EnumMap<>(LocalImpacto.class);
		for (LocalImpacto local : LocalImpacto.values()) {
			int valor = inteiro(objeto, local.name());
			if (valor == 0) {
				valor = inteiro(objeto, local.name().toLowerCase(Locale.ROOT));
			}
			lidos.put(local, Math.max(0, valor));
		}
		return lidos;
	}

	private int valorInicialEstimado(LocalImpacto local) {
		return switch (local) {
			case CASCO, MASTROS -> navioRigidez;
			case CARGA -> navioCarga;
			case TRIPULACAO -> navioTripulacao;
			case CANHOES -> navioCanhoes;
		};
	}

	private Set<TipoModificacao> lerModificacoes(JsonObject fonte) {
		Set<TipoModificacao> lidas = EnumSet.noneOf(TipoModificacao.class);
		for (JsonValue valor : fonte.getArray("modificacoes").orElse(JsonArray.empty()).values()) {
			String nome = valor instanceof JsonString texto ? texto.value()
					: valor instanceof JsonObject objeto ? objeto.getString("modificacao").orElse("")
							: "";
			if (nome.isBlank()) {
				continue;
			}
			try {
				lidas.add(TipoModificacao.valueOf(nome.trim().toUpperCase(Locale.ROOT)));
			} catch (IllegalArgumentException ignorado) {
				// modificação desconhecida no catálogo não afeta a tela
			}
		}
		return lidas;
	}

	private List<String> lerArmas(JsonObject fonte) {
		List<String> lidas = new ArrayList<>();
		for (JsonValue valor : fonte.getArray("armasEspeciais").orElse(JsonArray.empty()).values()) {
			String id = valor instanceof JsonString texto ? texto.value()
					: valor instanceof JsonObject objeto ? objeto.getString("id").orElse("") : "";
			if (!id.isBlank()) {
				lidas.add(id);
			}
		}
		return List.copyOf(lidas);
	}

	private int calcularCustoModificacao() {
		JsonObject habilidade = habilidadeDoCapitao();
		if (HabilidadeCapitao.MODIFICACOES_POR_UM_OURO.equalsIgnoreCase(
				habilidade.getString("codigo").orElse(""))) {
			JsonObject parametros = habilidade.getObject("parametros").orElse(JsonObject.empty());
			return Math.max(0, inteiroOuTexto(parametros, "custo", 1));
		}
		return CUSTO_MODIFICACAO_PADRAO;
	}

	private int calcularPontosGratuitosReparo() {
		JsonObject habilidade = habilidadeDoCapitao();
		if (!HabilidadeCapitao.REPARO_GRATUITO_PORTO_INGLES.equalsIgnoreCase(
				habilidade.getString("codigo").orElse(""))) {
			return 0;
		}
		JsonObject parametros = habilidade.getObject("parametros").orElse(JsonObject.empty());
		String nacao = parametros.getString("nacao").orElse("");
		if (!nacao.isBlank() && !nacao.equalsIgnoreCase(portoNacionalidade)) {
			return 0;
		}
		return Math.max(0, inteiroOuTexto(parametros, "pontos", 1));
	}

	private JsonObject habilidadeDoCapitao() {
		return recursos.getObject("capitao").orElse(JsonObject.empty())
				.getObject("habilidade").orElse(JsonObject.empty());
	}

	private int parametroModificacaoInteiro(TipoModificacao tipo, String chave, int padrao) {
		if (catalogo == null) {
			return padrao;
		}
		String valor = catalogo.parametrosModificacao(tipo).get(chave);
		if (valor == null || valor.isBlank()) {
			return padrao;
		}
		try {
			return Integer.parseInt(valor.trim());
		} catch (NumberFormatException e) {
			return padrao;
		}
	}

	private int calcularValorVendaNavioAtual() {
		TipoNavio atual = tipoNavioAtual();
		if (atual == null || !atual.podeVender()) {
			return 0;
		}
		int danoTotal = 0;
		for (LocalImpacto local : LocalImpacto.values()) {
			if (local != LocalImpacto.TRIPULACAO) {
				danoTotal += danoAtual(local);
			}
		}
		return PoliticaTrocaNavio.PADRAO.valorVendaNavio(atual.precoVenda(), modificacoes.size(), danoTotal);
	}

	private TipoNavio tipoNavioAtual() {
		if (navioTipo == null || navioTipo.isBlank()) {
			return null;
		}
		try {
			return TipoNavio.valueOf(navioTipo.toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	private int danoAtual(LocalImpacto local) {
		return danos.getOrDefault(local, 0);
	}

	private int maxDano(LocalImpacto local) {
		return maxDanos.getOrDefault(local, 0);
	}

	private int custoReparo(int pontos) {
		int gratuitos = Math.min(Math.max(0, pontos), pontosGratuitosReparo);
		return (pontos - gratuitos) * CUSTO_REPARO_POR_PONTO;
	}

	private static int inteiroOuTexto(JsonObject objeto, String chave, int padrao) {
		if (objeto == null) {
			return padrao;
		}
		int numero = inteiro(objeto, chave, Integer.MIN_VALUE);
		if (numero != Integer.MIN_VALUE) {
			return numero;
		}
		String texto = objeto.getString(chave).orElse("");
		if (texto.isBlank()) {
			return padrao;
		}
		try {
			return Integer.parseInt(texto.trim());
		} catch (NumberFormatException e) {
			return padrao;
		}
	}

	private String idArmaPossuida(ArmasEspeciais.Tipo tipo) {
		for (String id : armasEspeciais) {
			Carta carta = cartasArmaPorId.get(id);
			if (carta == null) {
				continue;
			}
			if (ArmasEspeciais.classificarEstruturado(carta).orElse(null) == tipo) {
				return id;
			}
		}
		return null;
	}

	private boolean modificacaoDoPortoDisponivel(TipoModificacao tipo) {
		return modificacaoDoPortoRevelada && modificacaoDoPorto == tipo;
	}

	@Override
	protected void paintComponent(Graphics g) {
		Graphics2D g2 = EstiloComercioPorto.preparar(g);
		int largura = getWidth();
		EstiloComercioPorto.pintarFundoMadeira(g2, largura, getHeight());
		pintarCabecalhoEstaleiro(g2, largura);
		g2.dispose();
	}

	private void pintarCabecalhoEstaleiro(Graphics2D g2, int largura) {
		String nomePorto = portoNome == null || portoNome.isBlank() ? "?"
				: portoNome.toUpperCase(Locale.ROOT);
		Font fonteTitulo = EstiloComercioPorto.fonte(Font.BOLD, 23f);
		String titulo = EstiloComercioPorto.textoQueCabe(g2, "ESTALEIRO - PORTO DE " + nomePorto,
				fonteTitulo, largura - 140);
		EstiloComercioPorto.pintarPlacaTitulo(g2, largura / 2, 8, titulo, 23f);

		g2.setColor(EstiloComercioPorto.cor(0x120A05, 130));
		g2.fillRect(0, 55, largura, ALTURA_CABECALHO - 58);
		g2.setColor(EstiloComercioPorto.OURO_ESCURO);
		g2.setStroke(new BasicStroke(1.6f));
		g2.drawLine(0, 56, largura, 56);
		g2.drawLine(0, ALTURA_CABECALHO - 3, largura, ALTURA_CABECALHO - 3);

		int margem = 18;
		int larguraEsq = (int) (largura * 0.28);
		int larguraDir = (int) (largura * 0.28);
		int inicioCentro = margem + larguraEsq;
		int inicioDir = Math.max(largura - margem - larguraDir, inicioCentro + 260);
		int centroX = (inicioCentro + inicioDir) / 2;

		pintarJogadorEstaleiro(g2, margem, larguraEsq);
		pintarNavioAtualCabecalho(g2, centroX, inicioDir - inicioCentro);
		pintarEstatisticasEstaleiro(g2, inicioDir, Math.max(180, largura - margem - inicioDir));
	}

	private void pintarJogadorEstaleiro(Graphics2D g2, int x, int larguraBloco) {
		int tamanho = 62;
		int y = 66;
		EstiloComercioPorto.desenharRetrato(g2, catalogo, capitaoId, capitaoNome, capitaoNacionalidade, x, y,
				tamanho);
		int textoX = x + tamanho + 12;
		int limite = Math.max(80, larguraBloco - tamanho - 18);
		Font fonteNome = EstiloComercioPorto.fonte(Font.BOLD, 15f);
		String nome = "CAPITÃO " + (capitaoNome == null || capitaoNome.isBlank()
				? "?" : capitaoNome.toUpperCase(Locale.ROOT));
		g2.setFont(fonteNome);
		String nomeVisivel = EstiloComercioPorto.textoQueCabe(g2, nome, fonteNome, limite - 32);
		g2.setColor(EstiloComercioPorto.CREME);
		g2.drawString(nomeVisivel, textoX, y + 20);
		int larguraNome = g2.getFontMetrics().stringWidth(nomeVisivel);
		EstiloComercioPorto.desenharBandeira(g2, capitaoNacionalidade,
				Math.min(textoX + larguraNome + 8, x + larguraBloco - 26), y + 7);
		Font fonteNavio = EstiloComercioPorto.fonte(Font.PLAIN, 13f);
		g2.setFont(fonteNavio);
		g2.setColor(new Color(0xD9C9A4));
		String navio = navioRotulo == null || navioRotulo.isBlank() ? "Sem embarcação" : navioRotulo;
		g2.drawString(EstiloComercioPorto.textoQueCabe(g2, navio, fonteNavio, limite), textoX, y + 42);
	}

	private void pintarNavioAtualCabecalho(Graphics2D g2, int centroX, int larguraDisponivel) {
		Font fonteTitulo = EstiloComercioPorto.fonte(Font.BOLD, 14f);
		g2.setFont(fonteTitulo);
		g2.setColor(EstiloComercioPorto.OURO_CLARO);
		String titulo = "NAVIO ATUAL: "
				+ (navioRotulo == null || navioRotulo.isBlank() ? "—" : navioRotulo.toUpperCase(Locale.ROOT));
		EstiloComercioPorto.textoCentralizado(g2,
				EstiloComercioPorto.textoQueCabe(g2, titulo, fonteTitulo, larguraDisponivel - 12), centroX, 86);
		Font fonteStats = EstiloComercioPorto.fonteSans(Font.BOLD, 11f);
		g2.setFont(fonteStats);
		g2.setColor(new Color(0xE2D3B2));
		String stats = "Casco " + (navioRigidez - danoAtual(LocalImpacto.CASCO)) + "/" + navioRigidez
				+ "  •  Velame " + (navioRigidez - danoAtual(LocalImpacto.MASTROS)) + "/" + navioRigidez
				+ "  •  Carga " + (navioCarga - danoAtual(LocalImpacto.CARGA)) + "/" + navioCarga;
		EstiloComercioPorto.textoCentralizado(g2,
				EstiloComercioPorto.textoQueCabe(g2, stats, fonteStats, larguraDisponivel - 12), centroX, 110);
		Font fonteDetalhe = EstiloComercioPorto.fonteSans(Font.PLAIN, 10.5f);
		g2.setFont(fonteDetalhe);
		g2.setColor(new Color(0xBFAE8C));
		String detalhe = "Canhões " + (navioCanhoes - danoAtual(LocalImpacto.CANHOES)) + "/" + navioCanhoes
				+ "  •  Tripulação " + (navioTripulacao - danoAtual(LocalImpacto.TRIPULACAO)) + "/"
				+ navioTripulacao + "  •  Manobra " + navioManobrabilidade;
		EstiloComercioPorto.textoCentralizado(g2,
				EstiloComercioPorto.textoQueCabe(g2, detalhe, fonteDetalhe, larguraDisponivel - 12), centroX, 128);
	}

	private void pintarEstatisticasEstaleiro(Graphics2D g2, int x, int largura) {
		int bloco = Math.max(60, largura / 2);
		desenharEstatistica(g2, x, bloco, "OURO DISPONÍVEL", EstiloComercioPorto.numero(ouro), 0);
		desenharEstatistica(g2, x + bloco, bloco, "AÇÕES RESTANTES",
				acoesRestantes + " / " + ACOES_POR_TURNO, 2);
	}

	private void desenharEstatistica(Graphics2D g2, int x, int largura, String rotulo, String valor,
			int tipoIcone) {
		int centroX = x + largura / 2;
		Font fonteRotulo = EstiloComercioPorto.fonteSans(Font.BOLD, 9.5f);
		g2.setFont(fonteRotulo);
		g2.setColor(new Color(0xD8C9A8));
		EstiloComercioPorto.textoCentralizado(g2,
				EstiloComercioPorto.textoQueCabe(g2, rotulo, fonteRotulo, largura - 6), centroX, 78);
		Font fonteValor = EstiloComercioPorto.fonte(Font.BOLD, 18f);
		g2.setFont(fonteValor);
		String valorVisivel = EstiloComercioPorto.textoQueCabe(g2, valor, fonteValor, largura - 26);
		int larguraValor = g2.getFontMetrics().stringWidth(valorVisivel);
		int inicio = centroX - (larguraValor + 20) / 2;
		int iconeY = 92;
		if (tipoIcone == 0) {
			EstiloComercioPorto.desenharMoeda(g2, inicio + 7, iconeY, 7);
		} else {
			EstiloComercioPorto.desenharAncora(g2, inicio + 7, iconeY, 15);
		}
		g2.setFont(fonteValor);
		g2.setColor(EstiloComercioPorto.OURO_CLARO);
		g2.drawString(valorVisivel, inicio + 20, iconeY + 6);
	}

	private static String rotuloLocal(LocalImpacto local) {
		return switch (local) {
			case CASCO -> "Casco";
			case MASTROS -> "Velame";
			case CARGA -> "Carga";
			case CANHOES -> "Canhões";
			case TRIPULACAO -> "Tripulação";
		};
	}

	private static String siglaLocal(LocalImpacto local) {
		return switch (local) {
			case CASCO -> "CS";
			case MASTROS -> "VL";
			case CARGA -> "CG";
			case CANHOES -> "CN";
			case TRIPULACAO -> "TP";
		};
	}

	private void enviarServico(String servico, Consumer<JsonObject.Builder> preencher, String descricao) {
		if (!podeOperar()) {
			mostrarErro(motivoIndisponivel());
			return;
		}
		JsonObject.Builder comando = JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", AcaoPorto.ATIVIDADE_ESTALEIRO)
				.put("servico", servico);
		if (preencher != null) {
			preencher.accept(comando);
		}
		enviar(comando.build(), descricao);
	}

	private void enviarReparo(LocalImpacto local, int pontos) {
		if (!podeOperar()) {
			mostrarErro(motivoIndisponivel());
			return;
		}
		if (atividadeUsada(AcaoPorto.chaveEstaleiro(AcaoPorto.SERVICO_REPARAR))) {
			mostrarErro("O reparo já foi realizado nesta ação de porto.");
			return;
		}
		int dano = danoAtual(local);
		if (pontos <= 0 || pontos > dano) {
			mostrarErro("Não há dano suficiente em " + rotuloLocal(local) + ".");
			return;
		}
		enviarServico(AcaoPorto.SERVICO_REPARAR, comando -> comando
				.put("local", local.name())
				.put("pontos", BigDecimal.valueOf(pontos)),
				"Reparar " + rotuloLocal(local) + " (" + pontos + " ponto(s))");
	}

	private void enviarCompraNavio(TipoNavio tipo) {
		if (!podeOperar()) {
			mostrarErro(motivoIndisponivel());
			return;
		}
		if (atividadeUsada(AcaoPorto.chaveEstaleiro(AcaoPorto.SERVICO_COMPRAR_NAVIO))) {
			mostrarErro("A compra de embarcação já foi realizada nesta ação de porto.");
			return;
		}
		if (!tipo.podeComprar()) {
			mostrarErro("A embarcação " + tipo.rotulo() + " não pode ser comprada no estaleiro.");
			return;
		}
		if (tipo.name().equalsIgnoreCase(navioTipo)) {
			mostrarErro("Esta já é a sua embarcação atual.");
			return;
		}
		enviarServico(AcaoPorto.SERVICO_COMPRAR_NAVIO,
				comando -> comando.put("navio", tipo.name()),
				"Comprar " + tipo.rotulo());
	}

	private void enviarModificacao(TipoModificacao tipo) {
		if (!podeOperar()) {
			mostrarErro(motivoIndisponivel());
			return;
		}
		boolean possui = modificacoes.contains(tipo);
		if (possui && tipo == TipoModificacao.CASCO_REFORCADO && cascoReforcadoUsado) {
			if (atividadeUsada(AcaoPorto.chaveEstaleiro(AcaoPorto.SERVICO_REATIVAR_CASCO))) {
				mostrarErro("A reativação do Casco reforçado já foi realizada nesta ação de porto.");
				return;
			}
			enviarServico(AcaoPorto.SERVICO_REATIVAR_CASCO, null, "Reativar Casco reforçado");
			return;
		}
		if (atividadeUsada(AcaoPorto.chaveEstaleiro(AcaoPorto.SERVICO_MODIFICACAO))) {
			mostrarErro("A compra de modificação já foi realizada nesta ação de porto.");
			return;
		}
		if (possui) {
			mostrarErro("O navio já possui a modificação " + tipo.rotulo() + ".");
			return;
		}
		if (!modificacaoDoPortoDisponivel(tipo)) {
			mostrarErro("A modificação " + tipo.rotulo() + " não está disponível neste porto.");
			return;
		}
		if (modificacoes.size() >= LIMITE_MODIFICACOES) {
			mostrarErro("Limite de " + LIMITE_MODIFICACOES + " modificações por embarcação.");
			return;
		}
		enviarServico(AcaoPorto.SERVICO_MODIFICACAO, null, "Instalar " + tipo.rotulo());
	}

	private void enviarArmaEspecial(ArmasEspeciais.Tipo tipo) {
		if (!podeOperar()) {
			mostrarErro(motivoIndisponivel());
			return;
		}
		if (atividadeUsada(AcaoPorto.chaveEstaleiro(AcaoPorto.SERVICO_ARMA_ESPECIAL))) {
			mostrarErro("A operação de arma especial já foi realizada nesta ação de porto.");
			return;
		}
		String possuida = idArmaPossuida(tipo);
		if (possuida != null) {
			enviarServico(AcaoPorto.SERVICO_ARMA_ESPECIAL, comando -> comando
					.put("operacao", "VENDER")
					.put("arma", possuida),
					"Vender " + tipo.rotulo());
			return;
		}
		String compra = idCompraArma.get(tipo);
		if (compra == null) {
			mostrarErro("Nenhuma carta de " + tipo.rotulo() + " disponível no catálogo.");
			return;
		}
		enviarServico(AcaoPorto.SERVICO_ARMA_ESPECIAL, comando -> comando
				.put("operacao", "COMPRAR")
				.put("arma", compra),
				"Comprar " + tipo.rotulo());
	}

	private static void desenharImagem(Graphics2D g2, BufferedImage imagem, int x, int y, int larguraMax,
			int alturaMax) {
		if (imagem == null) {
			return;
		}
		double escala = Math.min(larguraMax / (double) imagem.getWidth(), alturaMax / (double) imagem.getHeight());
		int largura = Math.max(1, (int) Math.round(imagem.getWidth() * escala));
		int altura = Math.max(1, (int) Math.round(imagem.getHeight() * escala));
		g2.drawImage(imagem, x + (larguraMax - largura) / 2, y + (alturaMax - altura) / 2, largura, altura,
				null);
	}

	private static void desenharBadge(Graphics2D g2, String sigla, int x, int y, int tamanho) {
		Ellipse2D circulo = new Ellipse2D.Double(x, y, tamanho, tamanho);
		g2.setPaint(new GradientPaint(x, y, new Color(0xD8C094), x + tamanho, y + tamanho, new Color(0xA8834C)));
		g2.fill(circulo);
		g2.setColor(new Color(0x6E5233));
		g2.setStroke(new BasicStroke(1.6f));
		g2.draw(circulo);
		Font fonte = EstiloComercioPorto.fonte(Font.BOLD, Math.max(10, tamanho * 0.34f));
		g2.setFont(fonte);
		g2.setColor(EstiloComercioPorto.TINTA);
		FontMetrics fm = g2.getFontMetrics();
		g2.drawString(sigla, x + (tamanho - fm.stringWidth(sigla)) / 2.0f,
				y + (tamanho - fm.getHeight()) / 2.0f + fm.getAscent());
	}

	private final class SecaoEstaleiro extends JPanel {

		private static final long serialVersionUID = 1L;
		private final String titulo;

		SecaoEstaleiro(String titulo, Component conteudo) {
			this.titulo = titulo;
			setOpaque(false);
			setLayout(new BorderLayout());
			setBorder(BorderFactory.createEmptyBorder(30, 6, 6, 6));
			add(conteudo, BorderLayout.CENTER);
		}

		@Override
		protected void paintComponent(Graphics g) {
			Graphics2D g2 = EstiloComercioPorto.preparar(g);
			int largura = getWidth();
			int altura = getHeight();
			RoundRectangle2D fundo = new RoundRectangle2D.Double(1, 1, largura - 2, altura - 2, 14, 14);
			g2.setColor(EstiloComercioPorto.cor(0x1B1008, 215));
			g2.fill(fundo);
			g2.setColor(EstiloComercioPorto.OURO_ESCURO);
			g2.setStroke(new BasicStroke(2f));
			g2.draw(fundo);
			g2.setColor(EstiloComercioPorto.cor(0xE7C15B, 70));
			g2.setStroke(new BasicStroke(1f));
			g2.draw(new RoundRectangle2D.Double(6, 6, largura - 12, altura - 12, 10, 10));
			Font fonte = EstiloComercioPorto.fonte(Font.BOLD, 15f);
			g2.setFont(fonte);
			g2.setColor(EstiloComercioPorto.OURO_CLARO);
			EstiloComercioPorto.textoCentralizado(g2,
					EstiloComercioPorto.textoQueCabe(g2, titulo, fonte, largura - 24), largura / 2, 21);
			g2.dispose();
		}
	}

	private final class CartaoReparo extends JPanel {

		private static final long serialVersionUID = 1L;
		private final transient LocalImpacto local;
		private final EstiloComercioPorto.BotaoPorto botaoUm = new EstiloComercioPorto.BotaoPorto(
				"REPARAR +1", false, 12f);
		private final EstiloComercioPorto.BotaoPorto botaoTudo = new EstiloComercioPorto.BotaoPorto(
				"REPARAR TUDO", true, 12f);

		CartaoReparo(LocalImpacto local) {
			this.local = local;
			setLayout(null);
			setOpaque(false);
			setPreferredSize(new Dimension(300, 76));
			setMaximumSize(new Dimension(Integer.MAX_VALUE, 76));
			setMinimumSize(new Dimension(220, 76));
			setAlignmentX(Component.LEFT_ALIGNMENT);
			botaoUm.setName("reparar-" + local.name());
			botaoTudo.setName("repararTudo-" + local.name());
			botaoUm.addActionListener(evento -> enviarReparo(local, 1));
			botaoTudo.addActionListener(evento -> enviarReparo(local, danoAtual(local)));
			add(botaoUm);
			add(botaoTudo);
		}

		@Override
		public void doLayout() {
			int largura = getWidth();
			int y = getHeight() - 31;
			int larguraUm = Math.min(124, Math.max(112, (largura - 24) / 3));
			botaoUm.setBounds(10, y, larguraUm, 26);
			botaoTudo.setBounds(10 + larguraUm + 8, y, Math.max(110, largura - (10 + larguraUm + 8) - 10), 26);
		}

		void atualizarEstado() {
			int dano = danoAtual(local);
			boolean usado = atividadeUsada(AcaoPorto.chaveEstaleiro(AcaoPorto.SERVICO_REPARAR));
			boolean pode = podeOperar() && !usado && dano > 0;
			botaoUm.setEnabled(pode);
			botaoTudo.setEnabled(pode);
			botaoTudo.setText(dano > 0 ? "REPARAR TUDO: " + custoReparo(dano) + " Ouro" : "SEM DANO");
			botaoUm.setToolTipText(dano > 0 ? "Repara 1 ponto de " + rotuloLocal(local) + " por "
					+ CUSTO_REPARO_POR_PONTO + " Ouro" : "Sem dano neste local");
			botaoTudo.setToolTipText(dano > 0 ? "Repara todos os " + dano + " ponto(s) de "
					+ rotuloLocal(local) : "Sem dano neste local");
			repaint();
		}

		@Override
		protected void paintComponent(Graphics g) {
			Graphics2D g2 = EstiloComercioPorto.preparar(g);
			int largura = getWidth();
			int altura = getHeight();
			EstiloComercioPorto.pintarCartaoPergaminho(g2, largura, altura);
			desenharBadge(g2, siglaLocal(local), 10, 8, 38);
			int textoX = 56;
			int larguraTexto = Math.max(60, largura - textoX - 10);
			Font fonteNome = EstiloComercioPorto.fonte(Font.BOLD, 13f);
			g2.setFont(fonteNome);
			g2.setColor(EstiloComercioPorto.TINTA);
			g2.drawString(EstiloComercioPorto.textoQueCabe(g2,
					rotuloLocal(local).toUpperCase(Locale.ROOT), fonteNome, larguraTexto), textoX, 21);
			Font fonteInfo = EstiloComercioPorto.fonteSans(Font.BOLD, 10.5f);
			g2.setFont(fonteInfo);
			g2.setColor(danoAtual(local) > 0 ? new Color(0x8B2E1E) : EstiloComercioPorto.TINTA_SUAVE);
			String info = "Dano: " + danoAtual(local) + " / " + maxDano(local) + "  •  "
					+ CUSTO_REPARO_POR_PONTO + " Ouro por ponto";
			g2.drawString(EstiloComercioPorto.textoQueCabe(g2, info, fonteInfo, larguraTexto), textoX, 37);
			g2.dispose();
		}
	}

	private final class CartaoModificacao extends JPanel {

		private static final long serialVersionUID = 1L;
		private final transient TipoModificacao tipo;
		private final EstiloComercioPorto.BotaoPorto botao = new EstiloComercioPorto.BotaoPorto(
				"INSTALAR", true, 12f);

		CartaoModificacao(TipoModificacao tipo) {
			this.tipo = tipo;
			setLayout(null);
			setOpaque(false);
			setPreferredSize(new Dimension(300, 64));
			setMaximumSize(new Dimension(Integer.MAX_VALUE, 64));
			setMinimumSize(new Dimension(220, 64));
			setAlignmentX(Component.LEFT_ALIGNMENT);
			botao.setName("modificacao-" + tipo.name());
			botao.addActionListener(evento -> enviarModificacao(tipo));
			add(botao);
		}

		@Override
		public void doLayout() {
			int largura = getWidth();
			int altura = getHeight();
			botao.setBounds(largura - 138, (altura - 26) / 2, 128, 26);
		}

		void atualizarEstado() {
			boolean possui = modificacoes.contains(tipo);
			boolean reativar = tipo == TipoModificacao.CASCO_REFORCADO && possui && cascoReforcadoUsado
					&& !atividadeUsada(AcaoPorto.chaveEstaleiro(AcaoPorto.SERVICO_REATIVAR_CASCO));
			boolean disponivel = !possui && modificacaoDoPortoDisponivel(tipo)
					&& !atividadeUsada(AcaoPorto.chaveEstaleiro(AcaoPorto.SERVICO_MODIFICACAO))
					&& modificacoes.size() < LIMITE_MODIFICACOES;
			boolean pode = podeOperar();
			if (reativar) {
				botao.setText("REATIVAR");
				botao.setEnabled(pode);
				botao.setToolTipText("Reativa o Casco reforçado por " + custoReativacaoCasco + " Ouro");
			} else if (possui) {
				botao.setText("COMPRADO ✓");
				botao.setEnabled(false);
				botao.setToolTipText("Modificação já instalada");
			} else if (disponivel) {
				botao.setText("INSTALAR");
				botao.setEnabled(pode);
				botao.setToolTipText("Instala a modificação por " + custoModificacao + " Ouro");
			} else {
				botao.setText(modificacaoDoPortoDisponivel(tipo) && modificacoes.size() >= LIMITE_MODIFICACOES
						? "LIMITE" : "INDISPONÍVEL");
				botao.setEnabled(false);
				botao.setToolTipText("Modificação não disponível neste porto");
			}
			repaint();
		}

		@Override
		protected void paintComponent(Graphics g) {
			Graphics2D g2 = EstiloComercioPorto.preparar(g);
			int largura = getWidth();
			int altura = getHeight();
			EstiloComercioPorto.pintarCartaoPergaminho(g2, largura, altura);
			desenharImagem(g2, ArtesMermar.tokenModificacao(tipo), 8, 8, 46, 46);
			int textoX = 58;
			int larguraTexto = Math.max(50, largura - textoX - 132);
			Font fonteNome = EstiloComercioPorto.fonte(Font.BOLD, 12f);
			g2.setFont(fonteNome);
			g2.setColor(EstiloComercioPorto.TINTA);
			g2.drawString(EstiloComercioPorto.textoQueCabe(g2,
					tipo.rotulo().toUpperCase(Locale.ROOT), fonteNome, larguraTexto), textoX, 19);
			Font fonteEfeito = EstiloComercioPorto.fonteSans(Font.PLAIN, 9.5f);
			g2.setFont(fonteEfeito);
			g2.setColor(EstiloComercioPorto.TINTA_SUAVE);
			g2.drawString(EstiloComercioPorto.textoQueCabe(g2, tipo.efeito(), fonteEfeito, larguraTexto),
					textoX, 33);
			String status = statusModificacao();
			g2.setColor(EstiloComercioPorto.TINTA_SUAVE);
			g2.drawString(EstiloComercioPorto.textoQueCabe(g2, status, fonteEfeito, larguraTexto), textoX, 48);
			g2.dispose();
		}

		private String statusModificacao() {
			if (modificacoes.contains(tipo)) {
				return tipo == TipoModificacao.CASCO_REFORCADO && cascoReforcadoUsado
						? "Inativo · reative por " + custoReativacaoCasco + " Ouro"
						: "Instalada no navio";
			}
			if (modificacaoDoPortoDisponivel(tipo)) {
				return "Disponível por " + custoModificacao + " Ouro";
			}
			return modificacaoDoPortoRevelada ? "Não disponível neste porto"
					: "Modificação do porto virada para baixo";
		}
	}

	private final class CartaoNavio extends JPanel {

		private static final long serialVersionUID = 1L;
		private final transient TipoNavio tipo;
		private final EstiloComercioPorto.BotaoPorto botao = new EstiloComercioPorto.BotaoPorto(
				"COMPRAR", true, 12.5f);

		CartaoNavio(TipoNavio tipo) {
			this.tipo = tipo;
			setLayout(null);
			setOpaque(false);
			setPreferredSize(new Dimension(300, 78));
			setMaximumSize(new Dimension(Integer.MAX_VALUE, 78));
			setMinimumSize(new Dimension(220, 78));
			setAlignmentX(Component.LEFT_ALIGNMENT);
			botao.setName("comprarNavio-" + tipo.name());
			botao.addActionListener(evento -> enviarCompraNavio(tipo));
			add(botao);
		}

		@Override
		public void doLayout() {
			int largura = getWidth();
			int altura = getHeight();
			botao.setBounds(largura - 126, altura - 30, 116, 25);
		}

		void atualizarEstado() {
			boolean atual = tipo.name().equalsIgnoreCase(navioTipo);
			boolean usado = atividadeUsada(AcaoPorto.chaveEstaleiro(AcaoPorto.SERVICO_COMPRAR_NAVIO));
			boolean pode = podeOperar() && !usado && !atual && tipo.podeComprar();
			botao.setEnabled(pode);
			if (atual) {
				botao.setText("SEU NAVIO");
			} else if (usado) {
				botao.setText("JÁ COMPRADO");
			} else {
				botao.setText("COMPRAR");
			}
			int custoLiquido = tipo.precoCompra() - valorVendaNavioAtual;
			botao.setToolTipText("Compra " + tipo.rotulo() + " por " + tipo.precoCompra()
					+ " Ouro; custo líquido " + custoLiquido + " Ouro");
			repaint();
		}

		@Override
		protected void paintComponent(Graphics g) {
			Graphics2D g2 = EstiloComercioPorto.preparar(g);
			int largura = getWidth();
			int altura = getHeight();
			EstiloComercioPorto.pintarCartaoPergaminho(g2, largura, altura);
			BufferedImage sprite = ArtesMermar.navio(corJogador, tipo.name());
			if (sprite != null) {
				desenharImagem(g2, sprite, 8, 12, 60, 46);
			} else {
				EstiloComercioPorto.desenharAncora(g2, 38, 35, 26);
			}
			int textoX = 74;
			int larguraTexto = Math.max(60, largura - textoX - 126);
			Font fonteNome = EstiloComercioPorto.fonte(Font.BOLD, 13f);
			g2.setFont(fonteNome);
			g2.setColor(EstiloComercioPorto.TINTA);
			g2.drawString(EstiloComercioPorto.textoQueCabe(g2,
					tipo.rotulo().toUpperCase(Locale.ROOT), fonteNome, larguraTexto), textoX, 19);
			Navio modelo = modelosNavio.get(tipo);
			Font fonteStats = EstiloComercioPorto.fonteSans(Font.BOLD, 9f);
			g2.setFont(fonteStats);
			g2.setColor(EstiloComercioPorto.TINTA_SUAVE);
			if (modelo != null) {
				g2.drawString(EstiloComercioPorto.textoQueCabe(g2,
						"Casco " + modelo.rigidez() + " · Carga " + modelo.carga(), fonteStats, larguraTexto),
						textoX, 33);
				g2.drawString(EstiloComercioPorto.textoQueCabe(g2,
						"Trip " + modelo.tripulacao() + " · Canh " + modelo.canhoes() + " · Man "
								+ modelo.manobrabilidade(), fonteStats, larguraTexto),
						textoX, 46);
			}
			Font fonteValor = EstiloComercioPorto.fonte(Font.BOLD, 12.5f);
			g2.setFont(fonteValor);
			g2.setColor(EstiloComercioPorto.TINTA);
			String preco = tipo.precoCompra() + " Ouro";
			FontMetrics fmValor = g2.getFontMetrics();
			g2.drawString(preco, largura - 10 - fmValor.stringWidth(preco), 19);
			Font fonteTroca = EstiloComercioPorto.fonteSans(Font.PLAIN, 9f);
			g2.setFont(fonteTroca);
			g2.setColor(EstiloComercioPorto.TINTA_SUAVE);
			String troca = textoTroca();
			g2.drawString(troca, largura - 10 - g2.getFontMetrics().stringWidth(troca), 33);
			g2.dispose();
		}

		private String textoTroca() {
			if (tipo.name().equalsIgnoreCase(navioTipo)) {
				return "Embarcação atual";
			}
			TipoNavio atual = tipoNavioAtual();
			if (atual != null && atual.podeVender()) {
				return "Troca: +" + valorVendaNavioAtual + " Ouro";
			}
			return atual == null ? "Sem troca" : "Abandona a atual";
		}
	}

	private final class CartaoArma extends JPanel {

		private static final long serialVersionUID = 1L;
		private final transient ArmasEspeciais.Tipo tipo;
		private final EstiloComercioPorto.BotaoPorto botao = new EstiloComercioPorto.BotaoPorto(
				"COMPRAR", true, 13f);

		CartaoArma(ArmasEspeciais.Tipo tipo) {
			this.tipo = tipo;
			setLayout(null);
			setOpaque(false);
			setPreferredSize(new Dimension(300, 82));
			botao.setName("arma-" + tipo.name());
			botao.addActionListener(evento -> enviarArmaEspecial(tipo));
			add(botao);
		}

		@Override
		public void doLayout() {
			int largura = getWidth();
			int altura = getHeight();
			botao.setBounds(largura - 122, altura - 29, 112, 25);
		}

		void atualizarEstado() {
			boolean possui = idArmaPossuida(tipo) != null;
			boolean usado = atividadeUsada(AcaoPorto.chaveEstaleiro(AcaoPorto.SERVICO_ARMA_ESPECIAL));
			boolean pode = podeOperar() && !usado;
			if (possui) {
				botao.setText("VENDER");
				botao.setEnabled(pode);
				botao.setToolTipText("Vende a arma possuída por " + VALOR_VENDA_ARMA + " Ouro");
			} else {
				botao.setText("COMPRAR");
				botao.setEnabled(pode && idCompraArma.get(tipo) != null);
				botao.setToolTipText("Compra a arma especial por " + CUSTO_COMPRA_ARMA + " Ouro");
			}
			repaint();
		}

		@Override
		protected void paintComponent(Graphics g) {
			Graphics2D g2 = EstiloComercioPorto.preparar(g);
			int largura = getWidth();
			int altura = getHeight();
			EstiloComercioPorto.pintarCartaoPergaminho(g2, largura, altura);
			BufferedImage token = ArtesMermar.tokenArmaEspecial(tipo);
			if (token != null) {
				desenharImagem(g2, token, 8, (altura - 64) / 2, 64, 64);
			} else {
				EstiloComercioPorto.desenharAncora(g2, 40, altura / 2, 30);
			}
			int textoX = 80;
			int larguraTexto = Math.max(70, largura - textoX - 10);
			Font fonteNome = EstiloComercioPorto.fonte(Font.BOLD, 12.5f);
			g2.setFont(fonteNome);
			g2.setColor(EstiloComercioPorto.TINTA);
			g2.drawString(EstiloComercioPorto.textoQueCabe(g2,
					tipo.rotulo().toUpperCase(Locale.ROOT), fonteNome, larguraTexto), textoX, 19);
			Font fonteDesc = EstiloComercioPorto.fonteSans(Font.PLAIN, 9.5f);
			g2.setFont(fonteDesc);
			g2.setColor(EstiloComercioPorto.TINTA_SUAVE);
			g2.drawString(EstiloComercioPorto.textoQueCabe(g2, tipo.descricao(), fonteDesc, larguraTexto),
					textoX, 34);
			int larguraStatus = Math.max(60, largura - textoX - 128);
			String situacao = idArmaPossuida(tipo) != null
					? "Possuída · venda " + VALOR_VENDA_ARMA + " Ouro"
					: "Disponível · compra " + CUSTO_COMPRA_ARMA + " Ouro";
			g2.drawString(EstiloComercioPorto.textoQueCabe(g2, situacao, fonteDesc, larguraStatus),
					textoX, 49);
			g2.dispose();
		}
	}

	private final class PainelResumoNavio extends JPanel {

		private static final long serialVersionUID = 1L;

		PainelResumoNavio() {
			setOpaque(false);
		}

		@Override
		protected void paintComponent(Graphics g) {
			Graphics2D g2 = EstiloComercioPorto.preparar(g);
			int largura = getWidth();
			int altura = getHeight();
			RoundRectangle2D fundo = new RoundRectangle2D.Double(1, 1, largura - 2, altura - 2, 12, 12);
			g2.setColor(EstiloComercioPorto.cor(0x1B1008, 205));
			g2.fill(fundo);
			g2.setColor(EstiloComercioPorto.OURO_ESCURO);
			g2.setStroke(new BasicStroke(1.6f));
			g2.draw(fundo);

			Font fonteTitulo = EstiloComercioPorto.fonte(Font.BOLD, 13.5f);
			g2.setFont(fonteTitulo);
			g2.setColor(EstiloComercioPorto.OURO_CLARO);
			String titulo = "NAVIO ATUAL: "
					+ (navioRotulo == null || navioRotulo.isBlank() ? "—" : navioRotulo.toUpperCase(Locale.ROOT));
			g2.drawString(EstiloComercioPorto.textoQueCabe(g2, titulo, fonteTitulo, largura - 24), 14, 22);

			Font fonteDetalhe = EstiloComercioPorto.fonteSans(Font.BOLD, 10.5f);
			g2.setFont(fonteDetalhe);
			g2.setColor(new Color(0xE2D3B2));
			String detalhe = "Casco " + (navioRigidez - danoAtual(LocalImpacto.CASCO)) + "/" + navioRigidez
					+ "  •  Velame " + (navioRigidez - danoAtual(LocalImpacto.MASTROS)) + "/" + navioRigidez
					+ "  •  Carga " + (navioCarga - danoAtual(LocalImpacto.CARGA)) + "/" + navioCarga
					+ "  •  Canhões " + (navioCanhoes - danoAtual(LocalImpacto.CANHOES)) + "/" + navioCanhoes;
			g2.drawString(EstiloComercioPorto.textoQueCabe(g2, detalhe, fonteDetalhe, largura - 28), 14, 42);

			Font fonteDica = EstiloComercioPorto.fonteSans(Font.PLAIN, 10f);
			g2.setFont(fonteDica);
			g2.setColor(new Color(0xBFAE8C));
			g2.drawString(EstiloComercioPorto.textoQueCabe(g2, textoLegenda(), fonteDica, largura - 28), 14, 57);
			g2.dispose();
		}
	}
}
