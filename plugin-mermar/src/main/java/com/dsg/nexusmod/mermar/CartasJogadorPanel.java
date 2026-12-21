package com.dsg.nexusmod.mermar;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingConstants;
import javax.swing.UIManager;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.json.JsonString;
import com.dsg.nexusmod.json.JsonValue;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.dominio.LocalImpacto;

/**
 * Cartões privados do jogador exibidos acima das abas de ações: "Seu capitão",
 * "Sua embarcação" e, dentro dela, o cartão "A bordo" com as abas de carga,
 * cartas de glória, missão e rumor. Somente dados da visão privada do próprio
 * jogador são exibidos.
 */
final class CartasJogadorPanel extends JPanel {

	private static final long serialVersionUID = 1L;

	private static final String[] PERICIAS_ROTULOS = { "Navegação", "Rastrear", "Liderança", "Influência" };
	private static final String[] PERICIAS_CHAVES = { "navegacao", "rastrear", "lideranca", "influencia" };
	private static final LocalImpacto[] LOCAIS = { LocalImpacto.CASCO, LocalImpacto.MASTROS,
			LocalImpacto.CARGA, LocalImpacto.TRIPULACAO, LocalImpacto.CANHOES };
	private static final String[] LOCAIS_ROTULOS = { "Casco", "Mastros", "Carga", "Tripulação", "Canhões" };

	private final CartaoCapitao cartaoCapitao;
	private final CartaoEmbarcacao cartaoEmbarcacao;

	CartasJogadorPanel(Catalogo catalogo) {
		this.cartaoCapitao = new CartaoCapitao(catalogo);
		this.cartaoEmbarcacao = new CartaoEmbarcacao(catalogo);
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setOpaque(false);
		setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
		cartaoCapitao.setAlignmentX(Component.LEFT_ALIGNMENT);
		cartaoEmbarcacao.setAlignmentX(Component.LEFT_ALIGNMENT);
		add(cartaoCapitao);
		add(Box.createVerticalStrut(8));
		add(cartaoEmbarcacao);
	}

	void atualizar(JsonObject visaoPublica, JsonObject visaoPrivada, JsonObject payloadCompleto, String jogadorId) {
		JsonObject publica = visaoPublica == null ? JsonObject.empty() : visaoPublica;
		JsonObject privada = visaoPrivada == null ? JsonObject.empty() : visaoPrivada;
		JsonObject payload = payloadCompleto == null ? JsonObject.empty() : payloadCompleto;
		JsonObject preparacao = payload.getObject("preparacao").orElse(JsonObject.empty());
		JsonObject prepPublica = preparacao.getObject("publica").orElse(JsonObject.empty());
		JsonObject prepPrivada = preparacao.getObject("privada").orElse(JsonObject.empty());
		JsonObject recursos = privada.getObject("recursos").orElse(JsonObject.empty());
		if (recursos.isEmpty()) {
			recursos = prepPrivada;
		}
		String id = jogadorId == null || jogadorId.isBlank()
				? privada.getString("jogador").orElse("")
				: jogadorId;
		cartaoCapitao.atualizar(publica, recursos, prepPrivada, prepPublica, id);
		cartaoEmbarcacao.atualizar(publica, recursos, prepPrivada, prepPublica, id);
		revalidate();
		repaint();
	}

	@Override
	public Dimension getMaximumSize() {
		Dimension preferido = getPreferredSize();
		return new Dimension(Integer.MAX_VALUE, preferido.height);
	}

	String textoCapitao() {
		return cartaoCapitao.resumo();
	}

	String textoEmbarcacao() {
		return cartaoEmbarcacao.resumo();
	}

	JTabbedPane abasABordo() {
		return cartaoEmbarcacao.abasABordo();
	}

	String textoAbaABordo(int indice) {
		return cartaoEmbarcacao.textoAba(indice);
	}

	private static class Cartao extends JPanel {

		private static final long serialVersionUID = 1L;

		Cartao() {
			setOpaque(false);
		}

		@Override
		protected void paintComponent(Graphics g) {
			Paleta p = Paleta.atual();
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int largura = getWidth();
			int altura = getHeight();
			g2.setColor(p.cartao());
			g2.fillRoundRect(0, 0, largura - 1, altura - 1, 14, 14);
			g2.setColor(p.borda());
			g2.drawRoundRect(0, 0, largura - 1, altura - 1, 14, 14);
			g2.dispose();
			super.paintComponent(g);
		}

		@Override
		public Dimension getMaximumSize() {
			Dimension preferido = getPreferredSize();
			return new Dimension(Integer.MAX_VALUE, preferido.height);
		}
	}

	private static final class CartaoCapitao extends Cartao {

		private static final long serialVersionUID = 1L;

		private final Catalogo catalogo;
		private final Cabecalho cabecalho = new Cabecalho("SEU CAPITÃO", "Visão do jogador", true);
		private final Avatar avatar = new Avatar();
		private final JLabel nomeLabel = new JLabel("Aguardando capitão");
		private final JLabel origemLabel = new JLabel("Porto de origem · —");
		private final TextoQuebrado habilidadeTexto = new TextoQuebrado();
		private final Habilidades habilidades = new Habilidades();
		private final JLabel gloriaValor = new JLabel("0/10");
		private final JLabel ouroEnterradoValor = new JLabel("0");

		private String nome = "—";
		private String origem = "—";
		private String habilidade = "";
		private int[] pericias = { 0, 0, 0, 0 };

		CartaoCapitao(Catalogo catalogo) {
			this.catalogo = catalogo;
			setLayout(new BorderLayout());
			add(cabecalho, BorderLayout.NORTH);

			Paleta p = Paleta.atual();
			JPanel corpo = new JPanel();
			corpo.setLayout(new BoxLayout(corpo, BoxLayout.Y_AXIS));
			corpo.setOpaque(false);
			corpo.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

			JPanel identidade = painelEsticavelX();
			avatar.setAlignmentY(Component.CENTER_ALIGNMENT);
			identidade.add(avatar);
			identidade.add(Box.createHorizontalStrut(10));

			JPanel textos = new JPanel();
			textos.setLayout(new BoxLayout(textos, BoxLayout.Y_AXIS));
			textos.setOpaque(false);
			nomeLabel.setFont(new Font(Font.SERIF, Font.PLAIN, 19));
			nomeLabel.setForeground(p.texto());
			nomeLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
			origemLabel.setFont(fonteBase(Font.PLAIN, 11.5f));
			origemLabel.setForeground(p.suave());
			origemLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
			textos.add(nomeLabel);
			textos.add(Box.createVerticalStrut(2));
			textos.add(origemLabel);
			textos.setAlignmentY(Component.CENTER_ALIGNMENT);
			identidade.add(textos);
			corpo.add(identidade);
			corpo.add(Box.createVerticalStrut(10));

			CaixaHabilidade caixa = new CaixaHabilidade();
			JLabel tituloHabilidade = new JLabel("Habilidade especial");
			tituloHabilidade.setFont(fonteBase(Font.BOLD, 11f));
			tituloHabilidade.setForeground(p.ouro());
			tituloHabilidade.setAlignmentX(Component.LEFT_ALIGNMENT);
			caixa.add(tituloHabilidade);
			caixa.add(Box.createVerticalStrut(2));
			habilidadeTexto.setAlignmentX(Component.LEFT_ALIGNMENT);
			caixa.add(habilidadeTexto);
			corpo.add(caixa);
			corpo.add(Box.createVerticalStrut(10));

			habilidades.setAlignmentX(Component.LEFT_ALIGNMENT);
			corpo.add(habilidades);
			add(corpo, BorderLayout.CENTER);

			JPanel sul = new JPanel(new BorderLayout());
			sul.setOpaque(false);
			JPanel rodape = new JPanel(new BorderLayout());
			rodape.setOpaque(false);
			rodape.setBorder(BorderFactory.createEmptyBorder(8, 12, 9, 12));
			rodape.add(linhaValor("Glória pública", gloriaValor, null), BorderLayout.WEST);
			rodape.add(linhaValor("Ouro enterrado", ouroEnterradoValor, " · privado"), BorderLayout.EAST);
			sul.add(criarSeparador(), BorderLayout.NORTH);
			sul.add(rodape, BorderLayout.CENTER);
			add(sul, BorderLayout.SOUTH);
		}

		void atualizar(JsonObject publica, JsonObject recursos, JsonObject prepPrivada, JsonObject prepPublica,
				String jogadorId) {
			JsonObject capitao = objeto(recursos, "capitao");
			if (capitao == null) {
				capitao = objeto(prepPrivada, "capitao");
			}
			if (capitao == null && prepPublica != null) {
				capitao = prepPublica.getObject("capitaes")
						.flatMap(capitaes -> capitaes.getObject(jogadorId))
						.orElse(null);
			}
			Paleta p = Paleta.atual();
			if (capitao == null || capitao.isEmpty()) {
				nome = "—";
				origem = "—";
				habilidade = "Dados do capitão aparecerão quando a preparação for revelada.";
				habilidadeTexto.definir(habilidade, fonteBase(Font.PLAIN, 11.5f), p.suave());
				nomeLabel.setText("Aguardando capitão");
				origemLabel.setText("Porto de origem · —");
				avatar.definirRetrato("", null);
				pericias = new int[] { 0, 0, 0, 0 };
				habilidades.definir(pericias);
				gloriaValor.setText("0/" + metaGloria(publica, prepPublica));
				ouroEnterradoValor.setText("0");
				return;
			}
			nome = capitao.getString("nome").orElse("?");
			origem = nomePorto(publica, catalogo, capitao.getString("portoOrigem").orElse(""));
			habilidade = capitao.getString("habilidadeEspecial").orElse("");
			habilidadeTexto.definir(habilidade, fonteBase(Font.PLAIN, 11.5f), p.texto());
			nomeLabel.setText(nome);
			origemLabel.setText("Porto de origem · " + origem);
			BufferedImage retrato = ArtesMermar.retratoCapitao(catalogo, capitao.getString("id").orElse(""), nome,
					capitao.getString("nacionalidade").orElse(""));
			avatar.definirRetrato(nome, retrato);
			JsonObject periciasJson = capitao.getObject("pericias").orElse(JsonObject.empty());
			pericias = new int[4];
			for (int i = 0; i < PERICIAS_CHAVES.length; i++) {
				pericias[i] = inteiro(periciasJson, PERICIAS_CHAVES[i]);
			}
			habilidades.definir(pericias);
			gloriaValor.setText(gloriaPublica(publica, prepPublica, jogadorId) + "/" + metaGloria(publica, prepPublica));
			ouroEnterradoValor.setText(String.valueOf(inteiro(recursos, "ouroEnterrado")));
		}

		String resumo() {
			return nome + " | Porto de origem · " + origem + " | Habilidade especial: " + habilidade
					+ " | Navegação " + pericias[0] + ", Rastrear " + pericias[1]
					+ ", Liderança " + pericias[2] + ", Influência " + pericias[3]
					+ " | Glória pública " + gloriaValor.getText()
					+ " | Ouro enterrado " + ouroEnterradoValor.getText() + " · privado";
		}
	}

	private static final class CartaoEmbarcacao extends Cartao {

		private static final long serialVersionUID = 1L;

		private final Catalogo catalogo;
		private final Cabecalho cabecalho = new Cabecalho("SUA EMBARCAÇÃO", "Sem danos", false);
		private final JLabel tipoLabel = new JLabel("Aguardando embarcação");
		private final JLabel subtituloLabel = new JLabel("Seu navio atual");
		private final IconeNavio iconeNavio = new IconeNavio();
		private final BarrasNavio barras = new BarrasNavio();
		private final CartaoABordo aBordo = new CartaoABordo();
		private final JLabel manobrabilidadeValor = new JLabel("—");
		private final JLabel ouroValor = new JLabel("0");

		private String tipo = "—";
		private String status = "Sem dados";

		CartaoEmbarcacao(Catalogo catalogo) {
			this.catalogo = catalogo;
			setLayout(new BorderLayout());
			add(cabecalho, BorderLayout.NORTH);

			Paleta p = Paleta.atual();
			JPanel corpo = new JPanel();
			corpo.setLayout(new BoxLayout(corpo, BoxLayout.Y_AXIS));
			corpo.setOpaque(false);
			corpo.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));

			JPanel identidade = painelEsticavelX();
			iconeNavio.setAlignmentY(Component.CENTER_ALIGNMENT);
			identidade.add(iconeNavio);
			identidade.add(Box.createHorizontalStrut(10));

			JPanel textos = new JPanel();
			textos.setLayout(new BoxLayout(textos, BoxLayout.Y_AXIS));
			textos.setOpaque(false);
			tipoLabel.setFont(new Font(Font.SERIF, Font.PLAIN, 16));
			tipoLabel.setForeground(p.texto());
			tipoLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
			subtituloLabel.setFont(fonteBase(Font.PLAIN, 10.5f));
			subtituloLabel.setForeground(p.suave());
			subtituloLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
			textos.add(tipoLabel);
			textos.add(Box.createVerticalStrut(1));
			textos.add(subtituloLabel);
			textos.setAlignmentY(Component.CENTER_ALIGNMENT);
			identidade.add(textos);
			corpo.add(Box.createVerticalStrut(2));
			corpo.add(identidade);
			corpo.add(Box.createVerticalStrut(8));

			barras.setAlignmentX(Component.LEFT_ALIGNMENT);
			corpo.add(barras);
			corpo.add(Box.createVerticalStrut(6));

			aBordo.setAlignmentX(Component.LEFT_ALIGNMENT);
			corpo.add(aBordo);
			corpo.add(Box.createVerticalStrut(4));
			add(corpo, BorderLayout.CENTER);

			JPanel sul = new JPanel(new BorderLayout());
			sul.setOpaque(false);
			JPanel rodape = new JPanel(new BorderLayout());
			rodape.setOpaque(false);
			rodape.setBorder(BorderFactory.createEmptyBorder(8, 12, 9, 12));
			rodape.add(linhaValor("Manobrabilidade", manobrabilidadeValor, null), BorderLayout.WEST);
			rodape.add(linhaValor("Ouro a bordo", ouroValor, null), BorderLayout.EAST);
			sul.add(criarSeparador(), BorderLayout.NORTH);
			sul.add(rodape, BorderLayout.CENTER);
			add(sul, BorderLayout.SOUTH);
		}

		void atualizar(JsonObject publica, JsonObject recursos, JsonObject prepPrivada, JsonObject prepPublica,
				String jogadorId) {
			JsonObject navio = objeto(recursos, "navio");
			if (navio == null) {
				navio = objeto(prepPrivada, "navio");
			}
			if (navio == null && prepPublica != null) {
				navio = prepPublica.getObject("navios")
						.flatMap(navios -> navios.getObject(jogadorId))
						.orElse(null);
			}
			JsonObject locais = objeto(recursos, "locaisImpacto");
			if (locais == null && navio != null) {
				locais = objeto(navio, "locaisImpacto");
			}
			JsonObject danos = objeto(recursos, "danos");
			int tripulacaoAtual = recursos.getNumber("tripulacaoAtual").map(BigDecimal::intValue).orElse(-1);
			List<BarrasNavio.Linha> linhas = new ArrayList<>();
			int totalDanos = 0;
			for (int i = 0; i < LOCAIS.length; i++) {
				LocalImpacto local = LOCAIS[i];
				int maximo = maximoLocal(local, locais, navio);
				int dano = danoLocal(danos, local);
				int atual = local == LocalImpacto.TRIPULACAO && tripulacaoAtual >= 0
						? Math.min(maximo, Math.max(0, tripulacaoAtual))
						: Math.max(0, maximo - dano);
				dano = Math.max(0, maximo - atual);
				totalDanos += dano;
				linhas.add(new BarrasNavio.Linha(LOCAIS_ROTULOS[i], atual, maximo,
						Math.min(dano, Math.max(0, BarrasNavio.TOTAL_SLOTS - atual))));
			}
			barras.definir(linhas);
			int corJogador = ArtesMermar.corJogador(publica, jogadorId);
			if (navio == null || navio.isEmpty()) {
				tipo = "—";
				status = "Sem dados";
				tipoLabel.setText("Aguardando embarcação");
				manobrabilidadeValor.setText("—");
				iconeNavio.definirSprite(null);
			} else {
				tipo = navio.getString("tipoRotulo").orElse("");
				if (tipo.isBlank()) {
					tipo = navio.getString("tipo").orElse("—");
				}
				status = totalDanos == 0 ? "Sem danos" : "Com danos (" + totalDanos + ")";
				tipoLabel.setText(tipo);
				manobrabilidadeValor.setText(String.valueOf(inteiro(navio, "manobrabilidade")));
				iconeNavio.definirSprite(ArtesMermar.navio(corJogador, tipo));
			}
			cabecalho.definirDireita(status);
			ouroValor.setText(String.valueOf(inteiro(recursos, "ouro")));
			aBordo.atualizar(recursos, publica, prepPrivada);
		}

		JTabbedPane abasABordo() {
			return aBordo.abas();
		}

		String textoAba(int indice) {
			return aBordo.textoAba(indice);
		}

		String resumo() {
			return tipo + " | " + status + " | " + barras.resumo() + " | Manobrabilidade "
					+ manobrabilidadeValor.getText() + " | Ouro a bordo " + ouroValor.getText();
		}
	}

	private static final class CartaoABordo extends Cartao {

		private static final long serialVersionUID = 1L;

		private final Cabecalho cabecalho = new Cabecalho("A BORDO", "Somente você", true);
		private final JTabbedPane abas = new JTabbedPane();
		private final PainelLista painelCarga = new PainelLista();
		private final PainelLista painelCartas = new PainelLista();
		private final PainelLista painelMissao = new PainelLista();
		private final PainelLista painelRumor = new PainelLista();

		CartaoABordo() {
			setLayout(new BorderLayout());
			add(cabecalho, BorderLayout.NORTH);
			abas.setTabLayoutPolicy(JTabbedPane.WRAP_TAB_LAYOUT);
			abas.setBorder(BorderFactory.createEmptyBorder(0, 6, 6, 6));
			abas.addTab("Carga 0", painelCarga);
			abas.addTab("Cartas de glória 0", painelCartas);
			abas.addTab("Missão 0", painelMissao);
			abas.addTab("Rumor 0", painelRumor);
			add(abas, BorderLayout.CENTER);
		}

		void atualizar(JsonObject recursos, JsonObject publica, JsonObject prepPrivada) {
			JsonObject fonte = recursos == null || recursos.isEmpty()
					? (prepPrivada == null ? JsonObject.empty() : prepPrivada)
					: recursos;
			JsonArray cargas = fonte.getArray("carga").orElse(JsonArray.empty());
			JsonArray cartas = fonte.getArray("cartas").filter(array -> !array.isEmpty())
					.orElseGet(() -> fonte.getArray("cartasGloria").orElse(JsonArray.empty()));
			JsonObject missao = objeto(fonte, "missao");
			JsonObject rumor = objeto(fonte, "rumor");
			int limite = publica.getNumber("limiteMaoGloria").map(BigDecimal::intValue).orElse(4);

			abas.setTitleAt(0, "Carga " + cargas.size());
			abas.setTitleAt(1, "Cartas de glória " + cartas.size());
			abas.setTitleAt(2, "Missão " + (missao == null ? 0 : 1));
			abas.setTitleAt(3, "Rumor " + (rumor == null ? 0 : 1));

			List<String> itensCarga = new ArrayList<>();
			for (JsonValue valor : cargas.values()) {
				itensCarga.add(descreverCarga(valor));
			}
			if (itensCarga.isEmpty()) {
				painelCarga.vazio("Nenhuma carga a bordo",
						"Cargas compradas no porto aparecerão aqui, em sua área privada.");
			} else {
				painelCarga.lista(itensCarga, null);
			}

			List<String> itensCartas = new ArrayList<>();
			for (JsonValue valor : cartas.values()) {
				itensCartas.add(descreverCarta(valor));
			}
			if (itensCartas.isEmpty()) {
				painelCartas.vazio("Nenhuma carta de glória em mãos",
						"Cartas de glória recebidas aparecerão aqui, em sua área privada.");
			} else {
				painelCartas.lista(itensCartas, "Limite normal de cartas de glória na mão: " + limite + ".");
			}

			if (missao == null) {
				painelMissao.vazio("Nenhuma missão em andamento",
						"Missões aceitas no porto aparecerão aqui.");
			} else {
				painelMissao.detalhe(tituloCarta(missao), missao.getString("texto").orElse(""));
			}

			if (rumor == null) {
				painelRumor.vazio("Nenhum rumor em mãos",
						"Rumores descobertos aparecerão aqui, em sua área privada.");
			} else {
				painelRumor.detalhe(tituloCarta(rumor), rumor.getString("texto").orElse(""));
			}
			revalidate();
		}

		JTabbedPane abas() {
			return abas;
		}

		String textoAba(int indice) {
			return switch (indice) {
				case 0 -> painelCarga.resumo();
				case 1 -> painelCartas.resumo();
				case 2 -> painelMissao.resumo();
				case 3 -> painelRumor.resumo();
				default -> "";
			};
		}
	}

	private static final class PainelLista extends JPanel {

		private static final long serialVersionUID = 1L;

		private String resumo = "";

		PainelLista() {
			setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
			setOpaque(false);
			setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
			setAlignmentX(Component.LEFT_ALIGNMENT);
		}

		String resumo() {
			return resumo;
		}

		void vazio(String titulo, String descricao) {
			limpar();
			Paleta p = Paleta.atual();
			JLabel tituloLabel = new JLabel(titulo);
			tituloLabel.setFont(fonteBase(Font.BOLD, 12f));
			tituloLabel.setForeground(p.texto());
			tituloLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
			add(tituloLabel);
			add(Box.createVerticalStrut(2));
			TextoQuebrado texto = new TextoQuebrado();
			texto.setAlignmentX(Component.LEFT_ALIGNMENT);
			texto.definir(descricao, fonteBase(Font.PLAIN, 11.5f), p.suave());
			add(texto);
			resumo = titulo + "\n" + descricao;
			revalidate();
		}

		void lista(List<String> itens, String rodape) {
			limpar();
			Paleta p = Paleta.atual();
			StringBuilder textoCompleto = new StringBuilder();
			for (int i = 0; i < itens.size(); i++) {
				if (i > 0) {
					add(Box.createVerticalStrut(3));
				}
				TextoQuebrado linha = new TextoQuebrado();
				linha.setAlignmentX(Component.LEFT_ALIGNMENT);
				String texto = "• " + itens.get(i);
				linha.definir(texto, fonteBase(Font.PLAIN, 11.5f), p.texto());
				add(linha);
				textoCompleto.append(texto).append('\n');
			}
			if (rodape != null && !rodape.isBlank()) {
				add(Box.createVerticalStrut(4));
				TextoQuebrado rodapeTexto = new TextoQuebrado();
				rodapeTexto.setAlignmentX(Component.LEFT_ALIGNMENT);
				rodapeTexto.definir(rodape, fonteBase(Font.PLAIN, 10.5f), p.suave());
				add(rodapeTexto);
				textoCompleto.append(rodape);
			}
			resumo = textoCompleto.toString().trim();
			revalidate();
		}

		void detalhe(String titulo, String descricao) {
			limpar();
			Paleta p = Paleta.atual();
			JLabel tituloLabel = new JLabel(titulo);
			tituloLabel.setFont(fonteBase(Font.BOLD, 12f));
			tituloLabel.setForeground(p.texto());
			tituloLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
			add(tituloLabel);
			if (descricao != null && !descricao.isBlank()) {
				add(Box.createVerticalStrut(2));
				TextoQuebrado texto = new TextoQuebrado();
				texto.setAlignmentX(Component.LEFT_ALIGNMENT);
				texto.definir(descricao, fonteBase(Font.PLAIN, 11.5f), p.suave());
				add(texto);
			}
			resumo = titulo + (descricao == null || descricao.isBlank() ? "" : "\n" + descricao);
			revalidate();
		}

		private void limpar() {
			removeAll();
			resumo = "";
		}
	}

	private static final class Cabecalho extends JPanel {

		private static final long serialVersionUID = 1L;

		private final JLabel direitaLabel;

		Cabecalho(String titulo, String direita, boolean cadeado) {
			super(new BorderLayout(8, 0));
			setOpaque(false);
			setBorder(BorderFactory.createEmptyBorder(9, 12, 8, 12));
			Paleta p = Paleta.atual();
			JLabel tituloLabel = new JLabel(titulo);
			tituloLabel.setFont(fonteComEspacamento(Font.BOLD, 11f, 0.08f));
			tituloLabel.setForeground(p.ouro());
			add(tituloLabel, BorderLayout.WEST);
			Icon icone = cadeado ? new IconeCadeado(p.suave()) : null;
			direitaLabel = new JLabel(direita, icone, SwingConstants.RIGHT);
			direitaLabel.setFont(fonteBase(Font.PLAIN, 10.5f));
			direitaLabel.setForeground(p.suave());
			direitaLabel.setIconTextGap(4);
			add(direitaLabel, BorderLayout.EAST);
		}

		void definirDireita(String texto) {
			direitaLabel.setText(texto);
		}
	}

	private static final class CaixaHabilidade extends JPanel {

		private static final long serialVersionUID = 1L;

		CaixaHabilidade() {
			setOpaque(false);
			setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
			setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 10));
			setAlignmentX(Component.LEFT_ALIGNMENT);
		}

		@Override
		public Dimension getMaximumSize() {
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}

		@Override
		protected void paintComponent(Graphics g) {
			Paleta p = Paleta.atual();
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setColor(p.cartaoInterno());
			g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
			g2.setColor(p.ouro());
			g2.fillRoundRect(0, 0, 3, getHeight(), 3, 3);
			g2.dispose();
			super.paintComponent(g);
		}
	}

	private static final class Avatar extends JComponent {

		private static final long serialVersionUID = 1L;

		private String inicial = "?";
		private BufferedImage retrato;

		Avatar() {
			setPreferredSize(new Dimension(52, 52));
			setMinimumSize(new Dimension(52, 52));
			setMaximumSize(new Dimension(52, 52));
		}

		void definirRetrato(String nome, BufferedImage novoRetrato) {
			String limpo = nome == null ? "" : nome.trim();
			inicial = limpo.isEmpty() ? "?"
					: new String(Character.toChars(Character.toUpperCase(limpo.codePointAt(0))));
			retrato = novoRetrato;
			repaint();
		}

		@Override
		protected void paintComponent(Graphics g) {
			Paleta p = Paleta.atual();
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int d = Math.min(getWidth(), getHeight());
			if (retrato != null) {
				g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
				g2.drawImage(retrato, 0, 0, d, d, null);
			} else {
				g2.setColor(p.cartaoInterno());
				g2.fillOval(0, 0, d - 1, d - 1);
				g2.setFont(new Font(Font.SERIF, Font.PLAIN, 22));
				g2.setColor(p.texto());
				FontMetrics fm = g2.getFontMetrics();
				int x = (d - fm.stringWidth(inicial)) / 2;
				int y = (d - fm.getHeight()) / 2 + fm.getAscent();
				g2.drawString(inicial, x, y);
			}
			g2.setColor(p.ouro());
			g2.setStroke(new BasicStroke(1.4f));
			g2.drawOval(0, 0, d - 1, d - 1);
			g2.dispose();
		}
	}

	private static final class Habilidades extends JComponent {

		private static final long serialVersionUID = 1L;

		private int[] valores = { 0, 0, 0, 0 };

		Habilidades() {
			setOpaque(false);
		}

		void definir(int... novos) {
			valores = novos == null || novos.length < 4 ? new int[] { 0, 0, 0, 0 } : novos.clone();
			repaint();
		}

		@Override
		public Dimension getPreferredSize() {
			return new Dimension(240, 42);
		}

		@Override
		public Dimension getMaximumSize() {
			return new Dimension(Integer.MAX_VALUE, 42);
		}

		@Override
		protected void paintComponent(Graphics g) {
			Paleta p = Paleta.atual();
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int largura = getWidth();
			int coluna = Math.max(1, largura / 4);
			for (int i = 0; i < 4; i++) {
				if (i > 0) {
					g2.setColor(p.borda());
					g2.drawLine(i * coluna, 4, i * coluna, Math.max(5, getHeight() - 4));
				}
				int centro = i * coluna + coluna / 2;
				g2.setFont(fonteBase(Font.BOLD, 16f));
				g2.setColor(p.ouro());
				desenharCentrado(g2, String.valueOf(valores[i]), centro, 18);
				g2.setFont(fonteBase(Font.PLAIN, 10f));
				g2.setColor(p.suave());
				desenharCentrado(g2, PERICIAS_ROTULOS[i], centro, 35);
			}
			g2.dispose();
		}
	}

	private static final class BarrasNavio extends JComponent {

		private static final long serialVersionUID = 1L;
		private static final int TOTAL_SLOTS = 5;
		private static final int ALTURA_LINHA = 21;

		private List<Linha> linhas = List.of();

		record Linha(String rotulo, int atual, int maximo, int dano) {
		}

		BarrasNavio() {
			setOpaque(false);
		}

		void definir(List<Linha> novas) {
			linhas = novas == null ? List.of() : List.copyOf(novas);
			revalidate();
			repaint();
		}

		@Override
		public Dimension getPreferredSize() {
			return new Dimension(240, Math.max(ALTURA_LINHA, linhas.size() * ALTURA_LINHA));
		}

		@Override
		public Dimension getMaximumSize() {
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}

		@Override
		protected void paintComponent(Graphics g) {
			Paleta p = Paleta.atual();
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int largura = getWidth();
			int larguraRotulo = 80;
			int larguraValor = 34;
			int inicioPips = larguraRotulo;
			int fimPips = Math.max(inicioPips + 20, largura - larguraValor - 8);
			int gap = 4;
			int larguraPip = Math.max(8, (fimPips - inicioPips - gap * (TOTAL_SLOTS - 1)) / TOTAL_SLOTS);
			for (int i = 0; i < linhas.size(); i++) {
				Linha linha = linhas.get(i);
				int base = i * ALTURA_LINHA + 14;
				g2.setFont(fonteBase(Font.PLAIN, 12f));
				g2.setColor(p.texto());
				g2.drawString(linha.rotulo(), 0, base);
				int yPip = i * ALTURA_LINHA + 6;
				int alturaPip = 7;
				int danoPips = Math.max(0, Math.min(linha.dano(), Math.max(0, TOTAL_SLOTS - linha.atual())));
				for (int k = 0; k < TOTAL_SLOTS; k++) {
					int x = inicioPips + k * (larguraPip + gap);
					if (k < linha.atual()) {
						g2.setColor(p.ouro());
					} else if (k < linha.atual() + danoPips) {
						g2.setColor(p.vermelho());
					} else {
						g2.setColor(p.trilho());
					}
					g2.fillRoundRect(x, yPip, larguraPip, alturaPip, 4, 4);
				}
				String valor = linha.atual() + "/" + linha.maximo();
				g2.setFont(fonteBase(Font.BOLD, 12f));
				g2.setColor(p.texto());
				FontMetrics fm = g2.getFontMetrics();
				g2.drawString(valor, largura - fm.stringWidth(valor), base);
			}
			g2.dispose();
		}

		String resumo() {
			List<String> partes = new ArrayList<>();
			for (Linha linha : linhas) {
				partes.add(linha.rotulo() + " " + linha.atual() + "/" + linha.maximo());
			}
			return String.join(", ", partes);
		}
	}

	private static final class IconeNavio extends JComponent {

		private static final long serialVersionUID = 1L;

		private BufferedImage sprite;

		IconeNavio() {
			setPreferredSize(new Dimension(68, 56));
			setMinimumSize(new Dimension(68, 56));
			setMaximumSize(new Dimension(68, 56));
		}

		void definirSprite(BufferedImage novoSprite) {
			sprite = novoSprite;
			repaint();
		}

		@Override
		protected void paintComponent(Graphics g) {
			Paleta p = Paleta.atual();
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int w = getWidth();
			int h = getHeight();
			g2.setColor(p.cartaoInterno());
			g2.fillRoundRect(0, 0, w - 1, h - 1, 10, 10);
			g2.setColor(p.borda());
			g2.drawRoundRect(0, 0, w - 1, h - 1, 10, 10);
			if (sprite != null) {
				g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
				int margem = 4;
				double larguraDisponivel = w - margem * 2.0;
				double alturaDisponivel = h - margem * 2.0;
				double escala = Math.min(larguraDisponivel / sprite.getWidth(), alturaDisponivel / sprite.getHeight());
				int largura = (int) Math.round(sprite.getWidth() * escala);
				int altura = (int) Math.round(sprite.getHeight() * escala);
				g2.drawImage(sprite, (w - largura) / 2, (h - altura) / 2, largura, altura, null);
			} else {
				g2.setColor(p.ouro());
				g2.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				Path2D casco = new Path2D.Double();
				casco.moveTo(w * 0.24, h * 0.62);
				casco.lineTo(w * 0.78, h * 0.62);
				casco.lineTo(w * 0.68, h * 0.74);
				casco.lineTo(w * 0.34, h * 0.74);
				casco.closePath();
				g2.draw(casco);
				g2.drawLine((int) (w * 0.51), (int) (h * 0.20), (int) (w * 0.51), (int) (h * 0.62));
				Path2D velaEsquerda = new Path2D.Double();
				velaEsquerda.moveTo(w * 0.51, h * 0.24);
				velaEsquerda.lineTo(w * 0.51, h * 0.55);
				velaEsquerda.lineTo(w * 0.32, h * 0.55);
				velaEsquerda.closePath();
				g2.fill(velaEsquerda);
				Path2D velaDireita = new Path2D.Double();
				velaDireita.moveTo(w * 0.53, h * 0.30);
				velaDireita.lineTo(w * 0.53, h * 0.55);
				velaDireita.lineTo(w * 0.70, h * 0.55);
				velaDireita.closePath();
				g2.fill(velaDireita);
			}
			g2.dispose();
		}
	}

	private static final class IconeCadeado implements Icon {

		private final Color cor;

		IconeCadeado(Color cor) {
			this.cor = cor;
		}

		@Override
		public int getIconWidth() {
			return 10;
		}

		@Override
		public int getIconHeight() {
			return 12;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y) {
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setColor(cor);
			g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g2.drawArc(x + 2, y, 6, 8, 0, 180);
			g2.fillRoundRect(x + 1, y + 5, 8, 6, 3, 3);
			g2.dispose();
		}
	}

	private static final class TextoQuebrado extends JComponent {

		private static final long serialVersionUID = 1L;
		private static final int LARGURA_PADRAO = 280;

		private String texto = "";
		private Font fonte = fonteBase(Font.PLAIN, 11.5f);
		private Color cor = Paleta.atual().texto();

		TextoQuebrado() {
			setOpaque(false);
		}

		void definir(String novoTexto, Font novaFonte, Color novaCor) {
			texto = novoTexto == null ? "" : novoTexto;
			fonte = novaFonte == null ? fonteBase(Font.PLAIN, 11.5f) : novaFonte;
			cor = novaCor == null ? Paleta.atual().texto() : novaCor;
			revalidate();
			repaint();
		}

		@Override
		public Dimension getPreferredSize() {
			int largura = getWidth() > 0 ? getWidth() : LARGURA_PADRAO;
			return new Dimension(largura, alturaPara(largura));
		}

		@Override
		public Dimension getMaximumSize() {
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}

		private int alturaPara(int largura) {
			if (texto.isBlank()) {
				return 0;
			}
			int altura = 0;
			FontRenderContext frc = new FontRenderContext(null, true, true);
			for (TextLayout layout : layouts(frc, largura)) {
				if (layout == null) {
					altura += (int) Math.ceil(fonte.getSize() * 0.6);
				} else {
					altura += (int) Math.ceil(layout.getAscent() + layout.getDescent() + layout.getLeading());
				}
			}
			return Math.max(0, altura);
		}

		private List<TextLayout> layouts(FontRenderContext frc, int largura) {
			List<TextLayout> resultado = new ArrayList<>();
			String[] paragrafos = texto.split("\n", -1);
			int larguraUtil = Math.max(24, largura);
			for (String paragrafo : paragrafos) {
				if (paragrafo.isEmpty()) {
					resultado.add(null);
					continue;
				}
				AttributedString atribuida = new AttributedString(paragrafo);
				atribuida.addAttribute(TextAttribute.FONT, fonte);
				atribuida.addAttribute(TextAttribute.FOREGROUND, cor);
				LineBreakMeasurer medidor = new LineBreakMeasurer(atribuida.getIterator(), frc);
				while (medidor.getPosition() < paragrafo.length()) {
					resultado.add(medidor.nextLayout(larguraUtil));
				}
			}
			return resultado;
		}

		@Override
		protected void paintComponent(Graphics g) {
			if (texto.isBlank()) {
				return;
			}
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			FontRenderContext frc = new FontRenderContext(null, true, true);
			int largura = getWidth() > 0 ? getWidth() : LARGURA_PADRAO;
			float y = 0;
			for (TextLayout layout : layouts(frc, largura)) {
				if (layout == null) {
					y += (float) (fonte.getSize() * 0.6);
					continue;
				}
				y += layout.getAscent();
				layout.draw(g2, 0, y);
				y += layout.getDescent() + layout.getLeading();
			}
			g2.dispose();
		}
	}

	private record Paleta(Color cartao, Color cartaoInterno, Color borda, Color texto, Color suave, Color ouro,
			Color vermelho, Color trilho) {

		static Paleta atual() {
			Color base = corOu("Panel.background", new Color(0x2B2B2B));
			Color texto = corOu("Label.foreground", new Color(0xDDE3EA));
			boolean escuro = luminancia(base) < 0.5;
			Color cartao = escuro ? misturar(base, new Color(0x18302C), 0.30)
					: misturar(base, Color.WHITE, 0.65);
			Color cartaoInterno = misturar(cartao, escuro ? Color.WHITE : Color.BLACK, 0.07);
			Color borda = misturar(cartao, texto, escuro ? 0.16 : 0.18);
			Color suave = misturar(texto, cartao, 0.42);
			Color ouro = escuro ? new Color(0xD9B45F) : new Color(0x946F17);
			Color vermelho = new Color(0xC6544D);
			Color trilho = misturar(cartao, texto, escuro ? 0.12 : 0.14);
			return new Paleta(cartao, cartaoInterno, borda, texto, suave, ouro, vermelho, trilho);
		}

		private static Color corOu(String chave, Color padrao) {
			Color cor = UIManager.getColor(chave);
			return cor == null ? padrao : cor;
		}

		private static double luminancia(Color cor) {
			return (0.299 * cor.getRed() + 0.587 * cor.getGreen() + 0.114 * cor.getBlue()) / 255.0;
		}

		private static Color misturar(Color a, Color b, double pesoB) {
			double p = Math.max(0, Math.min(1, pesoB));
			int r = (int) Math.round(a.getRed() * (1 - p) + b.getRed() * p);
			int g = (int) Math.round(a.getGreen() * (1 - p) + b.getGreen() * p);
			int bl = (int) Math.round(a.getBlue() * (1 - p) + b.getBlue() * p);
			return new Color(r, g, bl);
		}
	}

	private static JPanel painelEsticavelX() {
		JPanel painel = new JPanel() {
			private static final long serialVersionUID = 1L;

			@Override
			public Dimension getMaximumSize() {
				Dimension preferido = getPreferredSize();
				return new Dimension(Integer.MAX_VALUE, preferido.height);
			}
		};
		painel.setLayout(new BoxLayout(painel, BoxLayout.X_AXIS));
		painel.setOpaque(false);
		painel.setAlignmentX(Component.LEFT_ALIGNMENT);
		return painel;
	}

	private static JPanel linhaValor(String rotulo, JLabel valorLabel, String sufixo) {
		Paleta p = Paleta.atual();
		JPanel painel = new JPanel();
		painel.setLayout(new BoxLayout(painel, BoxLayout.X_AXIS));
		painel.setOpaque(false);
		JLabel rotuloLabel = new JLabel(rotulo);
		rotuloLabel.setFont(fonteBase(Font.PLAIN, 11.5f));
		rotuloLabel.setForeground(p.suave());
		valorLabel.setFont(fonteBase(Font.BOLD, 11.5f));
		valorLabel.setForeground(p.texto());
		painel.add(rotuloLabel);
		painel.add(Box.createHorizontalStrut(5));
		painel.add(valorLabel);
		if (sufixo != null && !sufixo.isBlank()) {
			JLabel sufixoLabel = new JLabel(sufixo);
			sufixoLabel.setFont(fonteBase(Font.PLAIN, 11.5f));
			sufixoLabel.setForeground(p.suave());
			painel.add(sufixoLabel);
		}
		return painel;
	}

	private static JComponent criarSeparador() {
		JComponent linha = new JComponent() {
			private static final long serialVersionUID = 1L;

			@Override
			protected void paintComponent(Graphics g) {
				g.setColor(Paleta.atual().borda());
				g.drawLine(0, 0, getWidth(), 0);
			}

			@Override
			public Dimension getPreferredSize() {
				return new Dimension(1, 1);
			}

			@Override
			public Dimension getMaximumSize() {
				return new Dimension(Integer.MAX_VALUE, 1);
			}
		};
		linha.setAlignmentX(Component.LEFT_ALIGNMENT);
		return linha;
	}

	private static Font fonteBase(int estilo, float tamanho) {
		Font base = UIManager.getFont("Label.font");
		if (base == null) {
			base = new Font(Font.SANS_SERIF, estilo, Math.round(tamanho));
		}
		return base.deriveFont(estilo, tamanho);
	}

	private static Font fonteComEspacamento(int estilo, float tamanho, float tracking) {
		Map<TextAttribute, Object> atributos = new HashMap<>();
		atributos.put(TextAttribute.TRACKING, tracking);
		return fonteBase(estilo, tamanho).deriveFont(atributos);
	}

	private static void desenharCentrado(Graphics2D g2, String texto, int centroX, int baseY) {
		FontMetrics fm = g2.getFontMetrics();
		g2.drawString(texto, centroX - fm.stringWidth(texto) / 2, baseY);
	}

	private static JsonObject objeto(JsonObject pai, String chave) {
		if (pai == null) {
			return null;
		}
		return pai.getObject(chave).orElse(null);
	}

	private static int inteiro(JsonObject objeto, String chave) {
		if (objeto == null) {
			return 0;
		}
		return objeto.getNumber(chave).map(BigDecimal::intValue).orElse(0);
	}

	private static int maximoLocal(LocalImpacto local, JsonObject locais, JsonObject navio) {
		String chave = local.name().toLowerCase(Locale.ROOT);
		if (locais != null && locais.contains(chave)) {
			return inteiro(locais, chave);
		}
		if (navio == null || navio.isEmpty()) {
			return 0;
		}
		return switch (local) {
			case CASCO, MASTROS -> inteiro(navio, "rigidez");
			case CARGA -> inteiro(navio, "carga");
			case TRIPULACAO -> inteiro(navio, "tripulacao");
			case CANHOES -> inteiro(navio, "canhoes");
		};
	}

	private static int danoLocal(JsonObject danos, LocalImpacto local) {
		if (danos == null) {
			return 0;
		}
		String chave = local.name().toLowerCase(Locale.ROOT);
		var valor = danos.getNumber(chave);
		if (valor.isEmpty()) {
			valor = danos.getNumber(local.name());
		}
		return valor.map(BigDecimal::intValue).orElse(0);
	}

	private static int gloriaPublica(JsonObject publica, JsonObject prepPublica, String jogadorId) {
		if (jogadorId == null || jogadorId.isBlank()) {
			return 0;
		}
		JsonObject publicaEfetiva = publica == null ? JsonObject.empty() : publica;
		JsonObject tabuleiro = publicaEfetiva.getObject("tabuleiro").orElse(JsonObject.empty());
		JsonObject prepEfetiva = prepPublica == null ? JsonObject.empty() : prepPublica;
		for (JsonObject fonte : List.of(publicaEfetiva, tabuleiro, prepEfetiva)) {
			JsonObject gloria = fonte.getObject("gloriaPublica").orElse(null);
			if (gloria == null) {
				gloria = fonte.getObject("trilhaGloria").flatMap(t -> t.getObject("valores")).orElse(null);
			}
			if (gloria != null) {
				var valor = gloria.getNumber(jogadorId);
				if (valor.isPresent()) {
					return valor.get().intValue();
				}
			}
		}
		return 0;
	}

	private static int metaGloria(JsonObject publica, JsonObject prepPublica) {
		JsonObject publicaEfetiva = publica == null ? JsonObject.empty() : publica;
		JsonObject tabuleiro = publicaEfetiva.getObject("tabuleiro").orElse(JsonObject.empty());
		JsonObject prepEfetiva = prepPublica == null ? JsonObject.empty() : prepPublica;
		for (JsonObject fonte : List.of(publicaEfetiva, tabuleiro, prepEfetiva)) {
			var meta = fonte.getObject("trilhaGloria").flatMap(t -> t.getNumber("meta"));
			if (meta.isPresent()) {
				return meta.get().intValue();
			}
		}
		return 10;
	}

	private static String nomePorto(JsonObject publica, Catalogo catalogo, String portoId) {
		if (portoId == null || portoId.isBlank()) {
			return "—";
		}
		if (publica != null) {
			JsonArray portos = publica.getArray("portos")
					.orElseGet(() -> publica.getObject("tabuleiro")
							.flatMap(tabuleiro -> tabuleiro.getArray("portos"))
							.orElse(JsonArray.empty()));
			for (JsonValue valor : portos.values()) {
				if (valor instanceof JsonObject porto && portoId.equals(porto.getString("id").orElse(""))) {
					String nome = porto.getString("nome").orElse("");
					if (!nome.isBlank()) {
						return nome;
					}
				}
			}
		}
		if (catalogo != null && catalogo.mapa() != null) {
			var zona = catalogo.mapa().portosPorId().get(portoId);
			if (zona != null && !zona.porto().isBlank()) {
				return zona.porto();
			}
		}
		return portoId;
	}

	private static String descreverCarga(JsonValue valor) {
		if (valor instanceof JsonObject objeto) {
			String id = objeto.getString("id").orElse("");
			String mercadoria = objeto.getString("mercadoria").orElse("");
			if (id.isBlank()) {
				return mercadoria;
			}
			return mercadoria.isBlank() || mercadoria.equals(id) ? id : id + " — " + mercadoria;
		}
		if (valor instanceof JsonString texto) {
			return texto.value();
		}
		return String.valueOf(valor.toJavaObject());
	}

	private static String descreverCarta(JsonValue valor) {
		if (valor instanceof JsonObject objeto) {
			String titulo = tituloCarta(objeto);
			String texto = objeto.getString("texto").orElse("");
			return texto.isBlank() ? titulo : titulo + " — " + resumir(texto, 90);
		}
		if (valor instanceof JsonString texto) {
			return texto.value();
		}
		return String.valueOf(valor.toJavaObject());
	}

	private static String tituloCarta(JsonObject objeto) {
		String nome = objeto.getString("nome").orElse("");
		if (!nome.isBlank()) {
			return nome;
		}
		String id = objeto.getString("id").orElse("");
		return id.isBlank() ? "Carta" : id;
	}

	private static String resumir(String texto, int limite) {
		String limpo = texto == null ? "" : texto.replace('\n', ' ').trim();
		return limpo.length() <= limite ? limpo : limpo.substring(0, limite) + "...";
	}
}
