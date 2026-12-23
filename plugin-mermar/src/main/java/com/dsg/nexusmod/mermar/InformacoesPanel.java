package com.dsg.nexusmod.mermar;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JToolTip;
import javax.swing.UIManager;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonNull;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.json.JsonValue;
import com.dsg.nexusmod.mermar.dominio.Carta;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.dominio.ZonaMapa;

/**
 * Painel de informações da partida: indicadores públicos (jogador ativo,
 * rodada, ações restantes, decisão pendente), resumo público da mesa, testes de
 * perícia, histórico público e mensagens privadas. Exibe somente os dados
 * presentes nas visões pública/privada enviadas pelo servidor.
 */
final class InformacoesPanel extends JPanel {

	private static final long serialVersionUID = 1L;

	private static final int ALTURA_LINHA_MESA = 24;

	private final Catalogo catalogo;
	private final JLabel titulo = new JLabel("Informações da partida");
	private final JTextArea indicadoresArea = criarArea(4);
	private final JTextArea mesaTopoArea = criarArea(1);
	private final JPanel missoesPainel = new JPanel();
	private final JTextArea mesaArea = criarArea(6);
	private final JTextArea testesArea = criarArea(4);
	private final JTextArea historicoArea = criarArea(5);
	private final JTextArea mensagensArea = criarArea(3);
	private CardSecao secaoMesa;
	private List<String> nomesMissoes = List.of();

	InformacoesPanel() {
		this(Catalogo.carregar());
	}

	InformacoesPanel(Catalogo catalogo) {
		this.catalogo = catalogo == null ? Catalogo.carregar() : catalogo;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setOpaque(false);
		setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

		PaletaInfo p = PaletaInfo.atual();
		titulo.setFont(titulo.getFont().deriveFont(Font.BOLD, titulo.getFont().getSize2D() + 4f));
		titulo.setForeground(p.acento());
		titulo.setAlignmentX(Component.LEFT_ALIGNMENT);
		add(titulo);
		add(Box.createVerticalStrut(10));
		adicionarSecao("Indicadores", indicadoresArea);
		adicionarSecaoMesa();
		adicionarSecao("Testes de perícia", testesArea);
		adicionarSecao("Histórico público", historicoArea);
		adicionarSecao("Mensagens privadas", mensagensArea);

		limpar();
	}

	private void adicionarSecao(String tituloSecao, JTextArea area) {
		JScrollPane rolagem = criarRolagem(area, Math.max(72, area.getRows() * ALTURA_LINHA_MESA + 8));
		CardSecao secao = novaSecao(tituloSecao);
		secao.add(rolagem);
		secao.setMaximumSize(new Dimension(Integer.MAX_VALUE,
				58 + Math.max(72, area.getRows() * ALTURA_LINHA_MESA + 8)));
		add(secao);
		add(Box.createVerticalStrut(8));
	}

	private void adicionarSecaoMesa() {
		missoesPainel.setLayout(new BoxLayout(missoesPainel, BoxLayout.Y_AXIS));
		missoesPainel.setOpaque(false);
		missoesPainel.setAlignmentX(Component.LEFT_ALIGNMENT);
		missoesPainel.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 2));

		JPanel conteudo = new JPanel();
		conteudo.setLayout(new BoxLayout(conteudo, BoxLayout.Y_AXIS));
		conteudo.setOpaque(false);
		conteudo.setAlignmentX(Component.LEFT_ALIGNMENT);
		conteudo.add(criarRolagem(mesaTopoArea, ALTURA_LINHA_MESA + 8));
		conteudo.add(missoesPainel);
		conteudo.add(criarRolagem(mesaArea, mesaArea.getRows() * ALTURA_LINHA_MESA + 8));

		secaoMesa = novaSecao("Mesa (pública)");
		secaoMesa.add(conteudo);
		ajustarAlturaSecaoMesa();
		add(secaoMesa);
		add(Box.createVerticalStrut(8));
	}

	private CardSecao novaSecao(String tituloSecao) {
		CardSecao secao = new CardSecao();
		secao.setAlignmentX(Component.LEFT_ALIGNMENT);
		JLabel tituloSessao = new JLabel(tituloSecao.toUpperCase(Locale.ROOT));
		tituloSessao.setFont(tituloSessao.getFont().deriveFont(Font.BOLD, 11f));
		tituloSessao.setForeground(PaletaInfo.atual().acento());
		tituloSessao.setAlignmentX(Component.LEFT_ALIGNMENT);
		secao.add(tituloSessao);
		secao.add(Box.createVerticalStrut(6));
		return secao;
	}

	private static JScrollPane criarRolagem(JTextArea area, int alturaConteudo) {
		JScrollPane rolagem = new JScrollPane(area);
		rolagem.setBorder(null);
		rolagem.setOpaque(false);
		rolagem.getViewport().setOpaque(false);
		rolagem.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		rolagem.setAlignmentX(Component.LEFT_ALIGNMENT);
		rolagem.setMaximumSize(new Dimension(Integer.MAX_VALUE, alturaConteudo));
		return rolagem;
	}

	private void ajustarAlturaSecaoMesa() {
		if (secaoMesa == null) {
			return;
		}
		int alturaTopo = ALTURA_LINHA_MESA + 8;
		int alturaMissoes = Math.max(24, missoesPainel.getPreferredSize().height);
		int alturaResto = mesaArea.getRows() * ALTURA_LINHA_MESA + 8;
		secaoMesa.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58 + alturaTopo + alturaMissoes + alturaResto));
	}

	private static JTextArea criarArea(int linhas) {
		JTextArea area = new JTextArea(linhas, 26);
		area.setEditable(false);
		area.setLineWrap(true);
		area.setWrapStyleWord(true);
		area.setOpaque(false);
		area.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 2));
		area.setFont(area.getFont().deriveFont(area.getFont().getSize2D()));
		area.setForeground(PaletaInfo.atual().texto());
		return area;
	}

	private static final class CardSecao extends JPanel {

		private static final long serialVersionUID = 1L;

		CardSecao() {
			super();
			setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
			setOpaque(false);
			setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
		}

		@Override
		protected void paintComponent(Graphics g) {
			PaletaInfo p = PaletaInfo.atual();
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setColor(p.cartao());
			g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
			g2.setColor(p.borda());
			g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
			g2.dispose();
			super.paintComponent(g);
		}
	}

	private record PaletaInfo(Color cartao, Color borda, Color texto, Color acento) {

		static PaletaInfo atual() {
			Color base = UIManager.getColor("Panel.background");
			if (base == null) {
				base = new Color(0x2B2B2B);
			}
			Color texto = UIManager.getColor("Label.foreground");
			if (texto == null) {
				texto = new Color(0xDDE3EA);
			}
			boolean escuro = luminancia(base) < 0.5;
			Color cartao = escuro ? misturar(base, new Color(0x18302C), 0.35)
					: misturar(base, Color.WHITE, 0.7);
			Color borda = misturar(cartao, texto, escuro ? 0.16 : 0.18);
			Color acento = escuro ? new Color(0xD9B45F) : new Color(0x946F17);
			return new PaletaInfo(cartao, borda, texto, acento);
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

	void atualizar(JsonObject visaoPublica, JsonObject visaoPrivada, JsonObject payloadCompleto) {
		JsonObject publica = visaoPublica == null ? JsonObject.empty() : visaoPublica;
		JsonObject privada = visaoPrivada == null ? JsonObject.empty() : visaoPrivada;
		if (publica.isEmpty() && payloadCompleto != null) {
			publica = payloadCompleto.getObject("visaoPublica").orElse(JsonObject.empty());
		}
		if (privada.isEmpty() && payloadCompleto != null) {
			privada = payloadCompleto.getObject("visaoPrivada").orElse(JsonObject.empty());
		}
		atualizarIndicadores(publica, privada);
		atualizarMesa(publica, payloadCompleto);
		atualizarTestes(publica);
		atualizarHistorico(publica, payloadCompleto);
		atualizarMensagensPrivadas(privada);
	}

	void limpar() {
		indicadoresArea.setText("Sem partida iniciada.");
		mesaTopoArea.setText("Aguardando estado público da mesa.");
		mesaArea.setText("");
		renderizarMissoes(List.of());
		testesArea.setText("Sem testes de perícia registrados.");
		historicoArea.setText("Sem ações públicas registradas.");
		mensagensArea.setText("Sem mensagens privadas.");
	}

	String textoIndicadores() {
		return indicadoresArea.getText();
	}

	String textoMesa() {
		StringBuilder texto = new StringBuilder(mesaTopoArea.getText());
		texto.append("\nMissões expostas: ")
				.append(nomesMissoes.isEmpty() ? "nenhuma" : String.join(", ", nomesMissoes));
		String resto = mesaArea.getText();
		if (resto != null && !resto.isBlank()) {
			texto.append("\n").append(resto);
		}
		return texto.toString();
	}

	List<String> nomesMissoesExpostas() {
		return nomesMissoes;
	}

	String textoHistorico() {
		return historicoArea.getText();
	}

	String textoMensagensPrivadas() {
		return mensagensArea.getText();
	}

	String textoTestesPericia() {
		return testesArea.getText();
	}

	private void atualizarIndicadores(JsonObject publica, JsonObject privada) {
		int rodada = numeroInteiro(publica, "rodada");
		String jogadorAtivo = publica.getString("jogadorAtivo").orElse("");
		int acoes = numeroInteiro(publica, "acoesRestantes");
		String aguardando = publica.getString("aguardandoDecisaoDe")
				.filter(texto -> !texto.isBlank())
				.or(() -> publica.getString("aguardandoJogador"))
				.orElse("");

		StringBuilder texto = new StringBuilder();
		texto.append("Rodada: ").append(rodada)
				.append(" | Jogador ativo: ").append(jogadorAtivo.isBlank() ? "—" : jogadorAtivo)
				.append("\nAções restantes: ").append(acoes);
		boolean acaoPortoUtilizada = publica.getBoolean("acaoPortoUtilizada").orElse(false);
		texto.append(" | Ação de porto: ").append(acaoPortoUtilizada ? "utilizada neste turno" : "disponível");
		JsonObject evento = publica.getObject("eventoAtual").orElse(null);
		if (evento != null && !evento.isEmpty()) {
			texto.append("\nEvento: ").append(evento.getString("id").orElse("?"))
					.append(evento.getBoolean("placeholder").orElse(false) ? " (placeholder)" : "");
			String efeitoCodigo = evento.getString("efeitoCodigo").orElse("");
			if (!efeitoCodigo.isBlank()) {
				texto.append(" [").append(efeitoCodigo).append("]");
				if (!evento.getBoolean("efeitoConfirmado").orElse(false)) {
					texto.append(evento.getBoolean("placeholder").orElse(false)
							? " (efeito provisório aplicado)"
							: " (efeito não confirmado)");
				}
			}
			String detalheEvento = detalheResolucaoEvento(publica, evento.getString("id").orElse(""));
			if (!detalheEvento.isBlank()) {
				texto.append("\n  → ").append(detalheEvento);
			}
		}
		JsonObject capitaoPrivado = privada.getObject("recursos")
				.flatMap(recursos -> recursos.getObject("capitao"))
				.orElse(null);
		if (capitaoPrivado != null) {
			JsonObject habilidade = capitaoPrivado.getObject("habilidade").orElse(null);
			if (habilidade != null) {
				String codigo = habilidade.getString("codigo").orElse("");
				boolean aplicavel = habilidade.getBoolean("provisoriaAplicavel").orElse(false);
				texto.append("\nHabilidade do capitão: ").append(codigo.isBlank() ? "—" : codigo)
						.append(aplicavel ? " (provisória aplicada)" : " (pendente)");
				String motivo = habilidade.getString("motivoPlaceholder").orElse("");
				if (!aplicavel && !motivo.isBlank()) {
					texto.append(" — ").append(motivo);
				}
			}
		}
		String motivoEncerramento = publica.getString("motivoEncerramento").orElse("");
		if (!motivoEncerramento.isBlank()) {
			texto.append("\nEncerrada: ").append(motivoEncerramento);
		}
		JsonObject resultado = publica.getObject("resultado").orElse(null);
		if (resultado != null && !resultado.isEmpty()) {
			String condicao = resultado.getString("condicaoEncerramento")
					.filter(textoCondicao -> !textoCondicao.isBlank())
					.orElse(motivoEncerramento);
			String desempate = resultado.getString("desempate").orElse("");
			List<String> vencedores = textos(resultado.getArray("vencedores").orElse(JsonArray.empty()));
			texto.append("\nCondição de encerramento: ").append(condicao.isBlank() ? "—" : condicao);
			if (!desempate.isBlank()) {
				texto.append("\nDesempate utilizado: ").append(desempate);
			}
			if (!vencedores.isEmpty()) {
				texto.append("\nVencedores: ").append(String.join(", ", vencedores));
			}
			JsonArray pontuacoes = resultado.getArray("pontuacoes").orElse(JsonArray.empty());
			for (JsonValue valor : pontuacoes.values()) {
				if (valor instanceof JsonObject pontuacao) {
					texto.append("\n  ").append(pontuacao.getString("jogador").orElse("?"))
							.append(": pública ").append(numeroInteiro(pontuacao, "gloriaPublica"))
							.append(" + secretos ").append(numeroInteiro(pontuacao, "pontosSecretos"))
							.append(" = ").append(numeroInteiro(pontuacao, "pontosTotais"))
							.append(" (ouro enterrado ").append(numeroInteiro(pontuacao, "ouroEnterrado"))
							.append(")");
				}
			}
		}
		JsonObject declaracao = publica.getObject("declaracaoVitoria").orElse(null);
		if (declaracao != null && !declaracao.isEmpty() && resultado == null) {
			texto.append("\nDeclaração de vitória: ")
					.append(declaracao.getString("jogador").orElse("?"))
					.append(" — glória pública ").append(numeroInteiro(declaracao, "gloriaPublica"))
					.append(" + secretos ").append(numeroInteiro(declaracao, "pontosSecretos"))
					.append(" = ").append(numeroInteiro(declaracao, "pontosTotais"))
					.append(" (ouro enterrado revelado ").append(numeroInteiro(declaracao, "ouroEnterrado"))
					.append(", meta ").append(numeroInteiro(declaracao, "meta")).append(")");
		}
		JsonObject combate = publica.getObject("combate").orElse(null);
		if (combate != null && !combate.isEmpty()) {
			boolean encerrado = combate.getBoolean("encerrado").orElse(false);
			texto.append("\nCombate: ").append(combate.getString("agressor").orElse("?"))
					.append(" x ").append(combate.getString("defensor").orElse("?"))
					.append(" | rodada ").append(numeroInteiro(combate, "rodada"))
					.append(" | ").append(combate.getString("desfecho").orElse(""))
					.append(encerrado ? " (encerrado)" : " (em andamento)");
		}
		JsonObject decisao = privada.getObject("decisaoPendente").orElse(null);
		if (decisao != null) {
			texto.append("\nDecisão pendente: SUA — ")
					.append(decisao.getString("descricao").orElse("escolha pendente"));
			List<String> opcoes = textos(decisao.getArray("opcoes").orElse(JsonArray.empty()));
			if (!opcoes.isEmpty()) {
				texto.append(" (opções legais: ").append(String.join(", ", opcoes)).append(")");
			}
		} else if (!aguardando.isBlank()) {
			texto.append("\nDecisão pendente: aguardando ").append(aguardando);
		} else {
			texto.append("\nDecisão pendente: nenhuma");
		}
		indicadoresArea.setText(texto.toString());
	}

	private void atualizarMesa(JsonObject publica, JsonObject payloadCompleto) {
		JsonObject mesa = publica.getObject("tabuleiro").orElse(publica);
		if (mesa.isEmpty() && payloadCompleto != null) {
			mesa = payloadCompleto.getObject("tabuleiro").orElse(mesa);
		}
		StringBuilder topo = new StringBuilder();
		boolean mapaPlaceholder = mesa.getBoolean("mapaPlaceholder").orElse(false);
		if (mapaPlaceholder) {
			topo.append(mesa.getString("avisoMapa").orElse("MAPA PLACEHOLDER — mapa oficial pendente"))
					.append("\n");
		}
		int zonas = mesa.getArray("zonas").map(JsonArray::size).orElse(0);
		int portos = mesa.getArray("portos").map(JsonArray::size).orElse(0);
		topo.append("Zonas: ").append(zonas).append(" | Portos: ").append(portos);
		mesaTopoArea.setText(topo.toString());

		atualizarMissoesExpostas(mesa);

		StringBuilder texto = new StringBuilder();
		JsonObject gloria = mesa.getObject("trilhaGloria")
				.flatMap(trilha -> trilha.getObject("valores"))
				.orElse(null);
		if (gloria == null) {
			gloria = mesa.getObject("gloriaPublica").orElse(JsonObject.empty());
		}
		texto.append("Glória pública: ").append(mapaValores(gloria));

		JsonObject trilhaRecompensas = mesa.getObject("trilhaRecompensas").orElse(JsonObject.empty());
		JsonObject recompensas = trilhaRecompensas.getObject("porJogador").orElse(JsonObject.empty());
		texto.append("\nRecompensas: ").append(mapaValores(recompensas));
		if (!trilhaRecompensas.isEmpty()) {
			if (trilhaRecompensas.getBoolean("placeholder").orElse(false)) {
				String motivo = trilhaRecompensas.getString("motivoPlaceholder")
						.or(() -> trilhaRecompensas.getString("aviso"))
						.orElse("fichas provisórias sem dados mínimos");
				texto.append(" | trilha pendente: ").append(motivo);
			} else {
				int fichasRecompensa = trilhaRecompensas.getArray("fichas").map(JsonArray::size).orElse(0);
				texto.append(" | trilha: ").append(fichasRecompensa).append(" fichas estruturadas");
			}
		}

		int mercadores = mesa.getArray("trilhaMercadores").map(JsonArray::size).orElse(0);
		int fichasNaTrilha = numeroInteiro(mesa, "fichasNaTrilhaMercadores");
		texto.append("\nMercadores: ").append(mercadores).append(" zonas (virados para baixo)")
				.append(" | na trilha: ").append(fichasNaTrilha);

		JsonObject reservas = mesa.getObject("reservas").orElse(JsonObject.empty());
		if (!reservas.isEmpty()) {
			texto.append("\nReservas: ").append(mapaValores(reservas));
		}

		List<String> navios = new ArrayList<>();
		publica.getArray("navios").ifPresent(array -> {
			for (JsonValue valor : array.values()) {
				if (valor instanceof JsonObject navio) {
					String jogador = navio.getString("jogador").orElse("?");
					JsonObject posicao = navio.getObject("posicao").orElse(JsonObject.empty());
					String local = posicao.getString("local").orElse("?");
					String zona = posicao.getString("zona").orElse("?");
					String porto = posicao.getString("porto").orElse("");
					navios.add(jogador + "=" + local + (porto.isBlank() ? " em " + zona
							: " em " + porto + "/" + (zona.isBlank() ? "?" : zona)));
				}
			}
		});
		if (!navios.isEmpty()) {
			texto.append("\nNavios públicos: ").append(String.join(", ", navios));
		}
		List<String> npcs = new ArrayList<>();
		publica.getArray("npcs").ifPresent(array -> {
			for (JsonValue valor : array.values()) {
				if (valor instanceof JsonObject npc) {
					npcs.add(npc.getString("id").orElse("?") + "="
							+ npc.getString("embarcacao").orElse("?") + " em "
							+ npc.getString("zona").orElse("?"));
				}
			}
		});
		if (!npcs.isEmpty()) {
			texto.append("\nNPCs públicos: ").append(String.join(", ", npcs));
		}
		mesaArea.setText(texto.toString());
	}

	private void atualizarMissoesExpostas(JsonObject mesa) {
		List<MissaoExposta> missoes = new ArrayList<>();
		mesa.getArray("missoesReveladas").ifPresent(array -> {
			for (JsonValue valor : array.values()) {
				if (valor instanceof JsonObject missao) {
					String id = missao.getString("id").orElse("");
					JsonObject detalhes = missao.getObject("detalhes").orElse(JsonObject.empty());
					Carta carta = buscarCarta(id);
					CartasCatalogo.Dados dados = carta == null ? null : CartasCatalogo.dadoDeCarta(catalogo, carta);
					String nome = dados != null && !dados.titulo().isBlank() ? dados.titulo()
							: detalhes.getString("nome").filter(texto -> !texto.isBlank())
									.orElse(id.isBlank() ? "?" : id);
					String local = detalhes.getString("local").orElse("");
					if (local.isBlank() && carta != null) {
						local = carta.detalhes().local();
					}
					missoes.add(new MissaoExposta(id, nome, nomeZonaDoLocal(local, mesa), dados));
				}
			}
		});
		renderizarMissoes(missoes);
	}

	private void renderizarMissoes(List<MissaoExposta> missoes) {
		nomesMissoes = missoes.stream().map(MissaoExposta::rotulo).toList();
		missoesPainel.removeAll();
		JLabel rotulo = new JLabel("Missões expostas:");
		rotulo.setFont(rotulo.getFont().deriveFont(Font.BOLD, rotulo.getFont().getSize2D() - 1f));
		rotulo.setForeground(PaletaInfo.atual().texto());
		rotulo.setAlignmentX(Component.LEFT_ALIGNMENT);
		missoesPainel.add(rotulo);
		if (missoes.isEmpty()) {
			JLabel nenhuma = new JLabel("nenhuma");
			nenhuma.setForeground(PaletaInfo.atual().texto());
			nenhuma.setAlignmentX(Component.LEFT_ALIGNMENT);
			nenhuma.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 0));
			missoesPainel.add(nenhuma);
		} else {
			for (MissaoExposta missao : missoes) {
				JLabel item = criarRotuloMissao(missao);
				item.setAlignmentX(Component.LEFT_ALIGNMENT);
				item.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 0));
				missoesPainel.add(item);
			}
		}
		missoesPainel.setMaximumSize(new Dimension(Integer.MAX_VALUE,
				Math.max(24, missoesPainel.getPreferredSize().height)));
		missoesPainel.revalidate();
		missoesPainel.repaint();
		ajustarAlturaSecaoMesa();
	}

	private JLabel criarRotuloMissao(MissaoExposta missao) {
		RotuloMissao rotulo = new RotuloMissao(missao.dados());
		rotulo.setText("<html><u>" + escaparHtml(missao.rotulo()) + "</u></html>");
		rotulo.setFont(rotulo.getFont().deriveFont(Font.BOLD));
		rotulo.setForeground(PaletaInfo.atual().acento());
		rotulo.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		rotulo.setToolTipText(missao.id().isBlank() ? missao.rotulo()
				: missao.rotulo() + " (" + missao.id() + ")");
		return rotulo;
	}

	private Carta buscarCarta(String id) {
		if (catalogo == null || id == null || id.isBlank()) {
			return null;
		}
		for (Carta carta : catalogo.cartas()) {
			if (carta.id().equalsIgnoreCase(id.trim())) {
				return carta;
			}
		}
		return null;
	}

	private String nomeZonaDoLocal(String local, JsonObject mesa) {
		if (local == null || local.isBlank()) {
			return "";
		}
		String zonaId = "";
		for (JsonValue valor : mesa.getArray("portos").orElse(JsonArray.empty()).values()) {
			if (valor instanceof JsonObject porto && local.equalsIgnoreCase(porto.getString("id").orElse(""))) {
				zonaId = porto.getString("zona").orElse("");
				String nomeZona = nomeDaZona(mesa, zonaId);
				if (!nomeZona.isBlank()) {
					return nomeZona;
				}
				break;
			}
		}
		if (catalogo != null && catalogo.mapa() != null) {
			ZonaMapa zona = catalogo.mapa().portosPorId().get(local);
			if (zona != null && !zona.nome().isBlank()) {
				return zona.nome();
			}
			ZonaMapa zonaDireta = catalogo.mapa().zona(local).orElse(null);
			if (zonaDireta != null && !zonaDireta.nome().isBlank()) {
				return zonaDireta.nome();
			}
		}
		return zonaId;
	}

	private String nomeDaZona(JsonObject mesa, String zonaId) {
		if (zonaId == null || zonaId.isBlank()) {
			return "";
		}
		for (JsonValue valor : mesa.getArray("zonas").orElse(JsonArray.empty()).values()) {
			if (valor instanceof JsonObject zona && zonaId.equalsIgnoreCase(zona.getString("id").orElse(""))) {
				return zona.getString("nome").orElse("");
			}
		}
		if (catalogo != null && catalogo.mapa() != null) {
			ZonaMapa zona = catalogo.mapa().zona(zonaId).orElse(null);
			if (zona != null) {
				return zona.nome();
			}
		}
		return "";
	}

	private static String escaparHtml(String texto) {
		return texto == null ? "" : texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	private record MissaoExposta(String id, String nome, String zonaNome, CartasCatalogo.Dados dados) {

		String rotulo() {
			return zonaNome == null || zonaNome.isBlank() ? nome : nome + " (" + zonaNome + ")";
		}
	}

	private static final class RotuloMissao extends JLabel {

		private static final long serialVersionUID = 1L;

		private final transient CartasCatalogo.Dados dados;

		RotuloMissao(CartasCatalogo.Dados dados) {
			this.dados = dados;
		}

		@Override
		public JToolTip createToolTip() {
			if (dados == null) {
				return super.createToolTip();
			}
			JComponent cartao = CartasCatalogoPanel.criarCartaoCarta(dados);
			cartao.setToolTipText(null);
			return new TooltipCarta(cartao);
		}
	}

	private static final class TooltipCarta extends JToolTip {

		private static final long serialVersionUID = 1L;

		private final JComponent conteudo;

		TooltipCarta(JComponent conteudo) {
			this.conteudo = conteudo;
			setLayout(new BorderLayout());
			setBorder(BorderFactory.createEmptyBorder());
			setOpaque(false);
			add(conteudo, BorderLayout.CENTER);
		}

		@Override
		public void setTipText(String tipText) {
			// A pré-visualização da carta substitui a dica textual padrão.
		}

		@Override
		public Dimension getPreferredSize() {
			return conteudo.getPreferredSize();
		}
	}

	private void atualizarTestes(JsonObject publica) {
		JsonArray testes = publica.getArray("testesPericia").orElse(JsonArray.empty());
		List<String> linhas = new ArrayList<>();
		for (JsonValue valor : testes.values()) {
			if (valor instanceof JsonObject teste) {
				StringBuilder linha = new StringBuilder();
				linha.append(teste.getString("jogador").orElse("?")).append(" — ")
						.append(teste.getString("pericia").orElse("?")).append(": ")
						.append(numeroInteiro(teste, "quantidadeDados")).append(" dado(s)");
				JsonArray modificadores = teste.getArray("modificadores").orElse(JsonArray.empty());
				if (!modificadores.isEmpty()) {
					linha.append(" (mod. ").append(numeroInteiro(teste, "totalModificadores")).append(")");
				}
				linha.append(", sucessos: ").append(numeroInteiro(teste, "sucessos"))
						.append(", soma: ").append(numeroInteiro(teste, "somaNumerica"))
						.append(" → ").append(teste.getBoolean("sucesso").orElse(false) ? "SUCESSO" : "FALHA");
				linhas.add(linha.toString());
			}
		}
		testesArea.setText(linhas.isEmpty() ? "Sem testes de perícia registrados." : String.join("\n", linhas));
	}

	private static String detalheResolucaoEvento(JsonObject publica, String eventoId) {
		if (eventoId == null || eventoId.isBlank()) {
			return "";
		}
		JsonArray resolucoes = publica.getArray("eventosResolvidos").orElse(JsonArray.empty());
		String detalhe = "";
		for (JsonValue valor : resolucoes.values()) {
			if (valor instanceof JsonObject resolucao
					&& eventoId.equals(resolucao.getString("evento").orElse(""))) {
				detalhe = resolucao.getString("detalhe").orElse("");
			}
		}
		return detalhe;
	}

	private void atualizarHistorico(JsonObject publica, JsonObject payloadCompleto) {
		JsonArray eventos = publica.getArray("eventos").orElse(null);
		if (eventos == null && payloadCompleto != null) {
			eventos = payloadCompleto.getArray("eventos").orElse(null);
		}
		if (eventos == null) {
			eventos = JsonArray.empty();
		}
		List<String> linhas = new ArrayList<>();
		for (JsonValue valor : eventos.values()) {
			if (valor instanceof JsonObject evento) {
				String linha = evento.getString("jogador").orElse("?") + ": "
						+ evento.getString("acao").orElse("?");
				String detalhe = evento.getString("detalhe").orElse("");
				if (!detalhe.isBlank()) {
					linha += " — " + detalhe;
				}
				linhas.add(linha);
			}
		}
		historicoArea.setText(linhas.isEmpty() ? "Sem ações públicas registradas." : String.join("\n", linhas));
	}

	private void atualizarMensagensPrivadas(JsonObject privada) {
		JsonArray mensagens = privada.getArray("mensagensPrivadas").orElse(JsonArray.empty());
		List<String> linhas = new ArrayList<>();
		for (JsonValue valor : mensagens.values()) {
			if (valor instanceof JsonObject mensagem) {
				linhas.add(mensagem.getString("texto").orElse(""));
			}
		}
		mensagensArea.setText(linhas.isEmpty() ? "Sem mensagens privadas." : String.join("\n", linhas));
	}

	private static List<String> textos(JsonArray array) {
		List<String> resultado = new ArrayList<>();
		for (JsonValue valor : array.values()) {
			if (valor != null && !(valor instanceof JsonNull)) {
				resultado.add(String.valueOf(valor.toJavaObject()));
			}
		}
		return resultado;
	}

	private static String mapaValores(JsonObject objeto) {
		if (objeto.isEmpty()) {
			return "—";
		}
		List<String> partes = new ArrayList<>();
		for (String chave : objeto.keys()) {
			partes.add(chave + "=" + formatarValor(objeto.get(chave)));
		}
		return String.join(", ", partes);
	}

	private static String valorOuAusente(JsonObject objeto, String chave) {
		JsonValue valor = objeto.get(chave);
		if (valor == null || valor instanceof JsonNull) {
			return "—";
		}
		String formatado = formatarValor(valor);
		return formatado.isBlank() ? "—" : formatado;
	}

	private static String listaOuValor(JsonObject objeto, String chave) {
		JsonValue valor = objeto.get(chave);
		if (valor == null || valor instanceof JsonNull) {
			return "—";
		}
		if (valor instanceof JsonArray array) {
			if (array.isEmpty()) {
				return "nenhuma";
			}
			List<String> itens = new ArrayList<>();
			for (JsonValue item : array.values()) {
				if (item instanceof JsonObject objetoItem) {
					itens.add(objetoItem.getString("id").or(() -> objetoItem.getString("texto"))
							.orElse(String.valueOf(item.toJavaObject())));
				} else {
					itens.add(formatarValor(item));
				}
			}
			return itens.size() + " (" + String.join(", ", itens) + ")";
		}
		return formatarValor(valor);
	}

	private static String formatarValor(JsonValue valor) {
		if (valor == null || valor instanceof JsonNull) {
			return "—";
		}
		if (valor instanceof JsonObject objeto) {
			return mapaValores(objeto);
		}
		if (valor instanceof JsonArray array) {
			List<String> itens = new ArrayList<>();
			for (JsonValue item : array.values()) {
				itens.add(formatarValor(item));
			}
			return "[" + String.join(", ", itens) + "]";
		}
		return String.valueOf(valor.toJavaObject());
	}

	private static int numeroInteiro(JsonObject objeto, String chave) {
		return objeto.getNumber(chave).map(BigDecimal::intValue).orElse(0);
	}
}
