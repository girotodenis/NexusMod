package com.dsg.nexusmod.mermar;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.swing.JPanel;
import javax.swing.Timer;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.json.JsonValue;
import com.dsg.nexusmod.mermar.dominio.Tabuleiro;

/**
 * Tabuleiro do Mermar pintado em Java2D com a visão pública autorizada pelo
 * servidor: zonas, adjacências placeholder, portos, demanda/modificação e
 * navios públicos em porto ou no mar. A camada estática é cacheada em
 * {@link BufferedImage}; os navios e o aviso de mapa placeholder são
 * redesenhados conforme a visão recebida.
 */
public class TabuleiroPanel extends JPanel {

	private static final long serialVersionUID = 1L;

	static final int QUADROS_POR_SEGUNDO = 30;
	private static final int INTERVALO_MS = 1000 / QUADROS_POR_SEGUNDO;
	private static final double VELOCIDADE_NORMALIZADA_POR_SEGUNDO = 0.35;
	private static final double PASSO_POR_QUADRO = VELOCIDADE_NORMALIZADA_POR_SEGUNDO / QUADROS_POR_SEGUNDO;
	private static final int TOTAL_ZONAS = 17;

	// Coordenadas normalizadas (0..1) dos centros das 17 zonas em formato de rota.
	private static final double[][] CENTROS_ZONAS = {
			{ 0.12, 0.20 }, { 0.31, 0.14 }, { 0.50, 0.18 }, { 0.69, 0.13 }, { 0.88, 0.21 },
			{ 0.76, 0.41 }, { 0.56, 0.45 }, { 0.37, 0.40 }, { 0.18, 0.44 },
			{ 0.10, 0.69 }, { 0.29, 0.66 }, { 0.49, 0.72 }, { 0.69, 0.66 }, { 0.89, 0.71 },
			{ 0.77, 0.88 }, { 0.52, 0.90 }, { 0.27, 0.88 } };

	private static final Color COR_MAR_TOPO = new Color(0x0E2A3D);
	private static final Color COR_MAR_BASE = new Color(0x07131E);
	private static final Color COR_ONDA = new Color(255, 255, 255, 14);
	private static final Color COR_ZONA_A = new Color(0x1F4E66);
	private static final Color COR_ZONA_B = new Color(0x235B72);
	private static final Color COR_ZONA_BORDA = new Color(0x7FD3EF);
	private static final Color COR_TEXTO = new Color(0xE6F4FA);

	private static final List<String> ZONAS_PADRAO = List.of(
			"Z01", "Z02", "Z03", "Z04", "Z05", "Z06", "Z07", "Z08", "Z09",
			"Z10", "Z11", "Z12", "Z13", "Z14", "Z15", "Z16", "Z17");
	private static final List<String> PORTOS_PADRAO = List.of(
			"P01", "P02", "P03", "P04", "P05", "P06", "P07", "P08",
			"P09", "P10", "P11", "P12", "P13", "P14", "P15", "P16");
	private static final Color[] CORES_JOGADORES = {
			new Color(0xE0B45C), new Color(0x6FC3DF), new Color(0xB58BE0), new Color(0xE27D7D),
			new Color(0x7DD99A), new Color(0xE0D06F) };

	private final Timer timer;
	private final List<SegmentoRota> segmentosRota;
	private final double perimetroRota;
	private final List<ZonaRender> zonasRender = new ArrayList<>();
	private final List<PortoRender> portosRender = new ArrayList<>();
	private final List<NavioRender> naviosRender = new ArrayList<>();

	private double distanciaPercorrida;
	private BufferedImage cacheMapa;
	private int cacheLargura;
	private int cacheAltura;
	private boolean mapaPlaceholder = true;
	private String avisoMapa = Tabuleiro.AVISO_MAPA_PLACEHOLDER;

	private record SegmentoRota(double ax, double ay, double dx, double dy, double comprimento) {
	}

	record PosicaoRota(double x, double y, double dx, double dy) {
	}

	record ZonaRender(String id, String nome, List<String> adjacentes, boolean possuiPorto, boolean placeholder) {
	}

	record PortoRender(String id, String nome, String zona, String nacionalidade, boolean placeholder,
			boolean demandaRevelada, String demandaTexto, boolean modificacaoRevelada, String modificacaoTexto) {
	}

	record NavioRender(String jogador, String zona, String porto, String local, String tipo, boolean proprio) {
	}

	public TabuleiroPanel() {
		if (CENTROS_ZONAS.length != TOTAL_ZONAS) {
			throw new IllegalStateException("O mapa placeholder deve ter " + TOTAL_ZONAS + " zonas");
		}
		setDoubleBuffered(true);
		setOpaque(true);
		setBackground(COR_MAR_BASE);
		setPreferredSize(new Dimension(900, 600));

		segmentosRota = new ArrayList<>(TOTAL_ZONAS);
		double perimetro = 0;
		for (int i = 0; i < TOTAL_ZONAS; i++) {
			double[] a = CENTROS_ZONAS[i];
			double[] b = CENTROS_ZONAS[(i + 1) % TOTAL_ZONAS];
			double dx = b[0] - a[0];
			double dy = b[1] - a[1];
			double comprimento = Math.hypot(dx, dy);
			segmentosRota.add(new SegmentoRota(a[0], a[1], dx, dy, comprimento));
			perimetro += comprimento;
		}
		perimetroRota = perimetro;

		timer = new Timer(INTERVALO_MS, e -> avancarQuadro());
		timer.setCoalesce(true);
		inicializarMapaPlaceholderPadrao();
	}

	public void iniciarAnimacao() {
		if (!timer.isRunning()) {
			timer.start();
		}
	}

	public void pararAnimacao() {
		if (timer.isRunning()) {
			timer.stop();
		}
	}

	public boolean isAnimando() {
		return timer.isRunning();
	}

	public void liberarRecursos() {
		pararAnimacao();
		cacheMapa = null;
		cacheLargura = 0;
		cacheAltura = 0;
	}

	void avancarQuadro() {
		distanciaPercorrida = (distanciaPercorrida + PASSO_POR_QUADRO) % perimetroRota;
		repaint();
	}

	PosicaoRota posicaoToken() {
		double distancia = distanciaPercorrida % perimetroRota;
		for (SegmentoRota segmento : segmentosRota) {
			if (distancia <= segmento.comprimento()) {
				double t = segmento.comprimento() <= 0 ? 0 : distancia / segmento.comprimento();
				return new PosicaoRota(segmento.ax() + segmento.dx() * t, segmento.ay() + segmento.dy() * t,
						segmento.dx(), segmento.dy());
			}
			distancia -= segmento.comprimento();
		}
		SegmentoRota ultimo = segmentosRota.get(segmentosRota.size() - 1);
		return new PosicaoRota(ultimo.ax() + ultimo.dx(), ultimo.ay() + ultimo.dy(), ultimo.dx(), ultimo.dy());
	}

	static int quantidadeZonas() {
		return TOTAL_ZONAS;
	}

	static double[][] centrosZonas() {
		return CENTROS_ZONAS.clone();
	}

	private void inicializarMapaPlaceholderPadrao() {
		zonasRender.clear();
		for (int i = 0; i < ZONAS_PADRAO.size(); i++) {
			String id = ZONAS_PADRAO.get(i);
			List<String> adjacentes = List.of(ZONAS_PADRAO.get((i + 1) % ZONAS_PADRAO.size()),
					ZONAS_PADRAO.get((i - 1 + ZONAS_PADRAO.size()) % ZONAS_PADRAO.size()));
			zonasRender.add(new ZonaRender(id, "Zona " + id + " (placeholder)", adjacentes,
					i < PORTOS_PADRAO.size(), true));
		}
		portosRender.clear();
		for (int i = 0; i < PORTOS_PADRAO.size(); i++) {
			String id = PORTOS_PADRAO.get(i);
			portosRender.add(new PortoRender(id, "Porto " + id + " (placeholder)", ZONAS_PADRAO.get(i),
					"DESCONHECIDA", true, false, "?", false, "?"));
		}
		naviosRender.clear();
		mapaPlaceholder = true;
		avisoMapa = Tabuleiro.AVISO_MAPA_PLACEHOLDER;
		cacheMapa = null;
	}

	/**
	 * Atualiza o tabuleiro com a visão pública autorizada pelo servidor.
	 * Nenhum dado privado é aceito ou desenhado aqui.
	 */
	public void atualizarVisaoPublica(JsonObject visaoPublica, String jogadorId) {
		if (visaoPublica == null) {
			limparVisao();
			return;
		}
		final JsonObject mesa = visaoPublica.getObject("tabuleiro").orElse(visaoPublica);
		mapaPlaceholder = mesa.getBoolean("mapaPlaceholder").orElse(true);
		avisoMapa = mesa.getString("avisoMapa").orElse(Tabuleiro.AVISO_MAPA_PLACEHOLDER);

		List<ZonaRender> novasZonas = new ArrayList<>();
		mesa.getArray("zonas").ifPresent(array -> {
			for (JsonValue valor : array.values()) {
				if (valor instanceof JsonObject zona && !zona.getString("id").orElse("").isBlank()) {
					List<String> adjacentes = new ArrayList<>();
					zona.getArray("adjacentes").ifPresent(lista -> lista.values().forEach(item -> {
						if (item instanceof com.dsg.nexusmod.json.JsonString texto) {
							adjacentes.add(texto.value());
						}
					}));
					novasZonas.add(new ZonaRender(zona.getString("id").orElse(""),
							zona.getString("nome").orElse(""), List.copyOf(adjacentes),
							zona.getBoolean("possuiPorto").orElse(false),
							zona.getBoolean("placeholder").orElse(mapaPlaceholder)));
				}
			}
		});
		if (!novasZonas.isEmpty()) {
			zonasRender.clear();
			zonasRender.addAll(novasZonas);
		}

		List<PortoRender> novosPortos = new ArrayList<>();
		mesa.getArray("portos").ifPresent(array -> {
			for (JsonValue valor : array.values()) {
				if (valor instanceof JsonObject porto && !porto.getString("id").orElse("").isBlank()) {
					JsonObject demanda = porto.getObject("demanda").orElse(JsonObject.empty());
					JsonObject modificacao = porto.getObject("modificacao").orElse(JsonObject.empty());
					boolean demandaRevelada = demanda.getBoolean("revelada").orElse(false);
					boolean modificacaoRevelada = modificacao.getBoolean("revelada").orElse(false);
					novosPortos.add(new PortoRender(
							porto.getString("id").orElse(""),
							porto.getString("nome").orElse(""),
							porto.getString("zona").orElse(""),
							porto.getString("nacionalidade").or(() -> porto.getString("nacao"))
									.orElse("DESCONHECIDA"),
							porto.getBoolean("placeholder").orElse(mapaPlaceholder),
							demandaRevelada,
							demandaRevelada ? demanda.getString("id").orElse("?") : "?",
							modificacaoRevelada,
							modificacaoRevelada ? modificacao.getString("id").orElse("?") : "?"));
				}
			}
		});
		portosRender.clear();
		portosRender.addAll(novosPortos);

		List<NavioRender> novosNavios = new ArrayList<>();
		JsonObject origemNavios = visaoPublica.getArray("navios").isPresent() ? visaoPublica : mesa;
		origemNavios.getArray("navios").ifPresent(array -> {
			for (JsonValue valor : array.values()) {
				if (valor instanceof JsonObject navio) {
					String jogador = navio.getString("jogador").orElse("");
					if (jogador.isBlank()) {
						continue;
					}
					JsonObject posicao = navio.getObject("posicao").orElse(JsonObject.empty());
					JsonObject dadosNavio = navio.getObject("navio").orElse(JsonObject.empty());
					String tipo = dadosNavio.getString("tipoRotulo")
							.or(() -> dadosNavio.getString("tipo"))
							.orElse("?");
					novosNavios.add(new NavioRender(jogador,
							posicao.getString("zona").orElse(""),
							posicao.getString("porto").orElse(""),
							posicao.getString("local").orElse("PORTO"),
							tipo,
							jogador.equals(jogadorId)));
				}
			}
		});
		naviosRender.clear();
		naviosRender.addAll(novosNavios);
		cacheMapa = null;
		repaint();
	}

	public void limparVisao() {
		inicializarMapaPlaceholderPadrao();
		repaint();
	}

	boolean isMapaPlaceholder() {
		return mapaPlaceholder;
	}

	String avisoMapa() {
		return avisoMapa;
	}

	List<ZonaRender> zonasRenderizadas() {
		return List.copyOf(zonasRender);
	}

	List<PortoRender> portosRenderizados() {
		return List.copyOf(portosRender);
	}

	List<NavioRender> naviosRenderizados() {
		return List.copyOf(naviosRender);
	}

	@Override
	protected void paintComponent(Graphics g) {
		super.paintComponent(g);
		int largura = getWidth();
		int altura = getHeight();
		if (largura <= 0 || altura <= 0) {
			return;
		}
		Graphics2D g2 = (Graphics2D) g.create();
		try {
			aplicarHints(g2);
			g2.drawImage(obterMapaCacheado(largura, altura), 0, 0, null);
			desenharNavios(g2, largura, altura);
			if (naviosRender.isEmpty()) {
				desenharToken(g2, largura, altura);
			}
		} finally {
			g2.dispose();
		}
	}

	private BufferedImage obterMapaCacheado(int largura, int altura) {
		if (cacheMapa == null || cacheLargura != largura || cacheAltura != altura) {
			BufferedImage imagem = new BufferedImage(largura, altura, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g2 = imagem.createGraphics();
			try {
				aplicarHints(g2);
				desenharMapa(g2, largura, altura);
			} finally {
				g2.dispose();
			}
			cacheMapa = imagem;
			cacheLargura = largura;
			cacheAltura = altura;
		}
		return cacheMapa;
	}

	private void desenharMapa(Graphics2D g2, int largura, int altura) {
		g2.setPaint(new GradientPaint(0, 0, COR_MAR_TOPO, 0, altura, COR_MAR_BASE));
		g2.fillRect(0, 0, largura, altura);

		desenharOndas(g2, largura, altura);

		double base = Math.min(largura, altura);
		double raioX = Math.max(18, base * 0.075);
		double raioY = Math.max(14, base * 0.060);

		desenharAdjacencias(g2, largura, altura);

		Font fonteZona = new Font(Font.SANS_SERIF, Font.BOLD, Math.max(10, (int) Math.round(base * 0.020)));
		g2.setFont(fonteZona);
		FontMetrics metrics = g2.getFontMetrics();
		for (int i = 0; i < zonasRender.size(); i++) {
			ZonaRender zona = zonasRender.get(i);
			double[] centro = centroNormalizado(zona.id(), i);
			double cx = centro[0] * largura;
			double cy = centro[1] * altura;
			Ellipse2D.Double forma = new Ellipse2D.Double(cx - raioX, cy - raioY, raioX * 2, raioY * 2);

			Color preenchimento = (i % 2 == 0 ? COR_ZONA_A : COR_ZONA_B);
			g2.setColor(new Color(preenchimento.getRed(), preenchimento.getGreen(), preenchimento.getBlue(), 165));
			g2.fill(forma);
			g2.setColor(COR_ZONA_BORDA);
			g2.setStroke(new BasicStroke(1.4f));
			g2.draw(forma);

			String rotulo = zona.id().isBlank() ? String.format("Z%02d", i + 1) : zona.id();
			int textoX = (int) Math.round(cx - metrics.stringWidth(rotulo) / 2.0);
			int textoY = (int) Math.round(cy + (metrics.getAscent() - metrics.getDescent()) / 2.0);
			g2.setColor(COR_TEXTO);
			g2.drawString(rotulo, textoX, textoY);
		}

		desenharPortos(g2, largura, altura, raioX, raioY, base);

		if (mapaPlaceholder) {
			Font fonteLegenda = new Font(Font.SANS_SERIF, Font.BOLD,
					Math.max(9, (int) Math.round(base * 0.018)));
			g2.setFont(fonteLegenda);
			g2.setColor(new Color(0xF2D08A));
			g2.drawString(avisoMapa, 12, altura - 12);
		}
	}

	private void desenharAdjacencias(Graphics2D g2, int largura, int altura) {
		Set<String> desenhadas = new HashSet<>();
		g2.setColor(new Color(127, 211, 239, 70));
		g2.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f,
				new float[] { 5f, 5f }, 0f));
		for (int i = 0; i < zonasRender.size(); i++) {
			ZonaRender zona = zonasRender.get(i);
			double[] origem = centroNormalizado(zona.id(), i);
			for (String adjacente : zona.adjacentes()) {
				String chave = zona.id().compareTo(adjacente) <= 0 ? zona.id() + "|" + adjacente
						: adjacente + "|" + zona.id();
				if (!desenhadas.add(chave)) {
					continue;
				}
				double[] destino = centroDaZona(adjacente);
				if (destino == null) {
					continue;
				}
				g2.draw(new Line2D.Double(origem[0] * largura, origem[1] * altura,
						destino[0] * largura, destino[1] * altura));
			}
		}
	}

	private void desenharPortos(Graphics2D g2, int largura, int altura, double raioX, double raioY, double base) {
		Font fontePorto = new Font(Font.SANS_SERIF, Font.PLAIN, Math.max(8, (int) Math.round(base * 0.015)));
		g2.setFont(fontePorto);
		for (PortoRender porto : portosRender) {
			double[] centro = centroDaZona(porto.zona());
			if (centro == null) {
				continue;
			}
			double px = centro[0] * largura + raioX * 0.95;
			double py = centro[1] * altura + raioY * 0.95;
			double s = Math.max(6, base * 0.018);
			Ellipse2D.Double marcador = new Ellipse2D.Double(px - s, py - s, s * 2, s * 2);
			g2.setColor(new Color(0x5B4636));
			g2.fill(marcador);
			g2.setColor(new Color(0xF2D08A));
			g2.setStroke(new BasicStroke(1.2f));
			g2.draw(marcador);
			g2.setColor(new Color(0xE6F4FA));
			g2.drawString(porto.id(), (float) (px - s), (float) (py + s * 2.3f));
			g2.setColor(porto.demandaRevelada() ? new Color(0x8FE3C0) : new Color(0x8A9AA8));
			g2.drawString("D:" + porto.demandaTexto(), (float) (px + s * 2), (float) (py + s * 4.5f));
			g2.setColor(porto.modificacaoRevelada() ? new Color(0xF2D08A) : new Color(0x8A9AA8));
			g2.drawString("M:" + porto.modificacaoTexto(), (float) (px + s * 2), (float) (py + s * 6.3f));
		}
	}

	private void desenharNavios(Graphics2D g2, int largura, int altura) {
		if (naviosRender.isEmpty()) {
			return;
		}
		double base = Math.min(largura, altura);
		double s = Math.max(8, base * 0.026);
		int pendentes = 0;
		for (int i = 0; i < naviosRender.size(); i++) {
			NavioRender navio = naviosRender.get(i);
			Color cor = CORES_JOGADORES[i % CORES_JOGADORES.length];
			double px;
			double py;
			boolean emPorto = !"MAR".equalsIgnoreCase(navio.local());
			boolean posicionado = false;
			if (emPorto) {
				PortoRender porto = portosRender.stream()
						.filter(candidato -> candidato.id().equals(navio.porto()))
						.findFirst().orElse(null);
				String zonaId = porto != null && !porto.zona().isBlank() ? porto.zona() : navio.zona();
				double[] centro = centroDaZona(zonaId);
				if (centro != null) {
					double raioX = Math.max(18, base * 0.075);
					double raioY = Math.max(14, base * 0.060);
					px = centro[0] * largura + raioX * 0.95 + (i - (naviosRender.size() - 1) / 2.0) * s * 0.9;
					py = centro[1] * altura + raioY * 0.95 - s * 1.6;
					posicionado = true;
				} else {
					px = 0;
					py = 0;
				}
			} else {
				double[] centro = centroDaZona(navio.zona());
				if (centro != null) {
					double angulo = (Math.PI * 2 * i) / Math.max(1, naviosRender.size());
					px = centro[0] * largura + Math.cos(angulo) * s * 1.2;
					py = centro[1] * altura + Math.sin(angulo) * s * 1.2;
					posicionado = true;
				} else {
					px = 0;
					py = 0;
				}
			}
			if (!posicionado) {
				px = 44 + pendentes * s * 4.5;
				py = altura - 38;
				pendentes++;
				g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, Math.max(9, (int) Math.round(base * 0.016))));
				g2.setColor(new Color(0xE0B45C));
				g2.drawString(navio.jogador() + " (" + (emPorto ? "porto" : "mar") + " pendente)",
						(float) (px - s), (float) (py + s * 2.2f));
			}
			desenharNavioToken(g2, px, py, s, cor, navio.proprio(), emPorto);
			g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(9, (int) Math.round(base * 0.016))));
			g2.setColor(cor);
			String rotulo = navio.jogador() + (emPorto ? " [porto]" : " [mar]");
			g2.drawString(rotulo, (float) (px - s * 1.5), (float) (py - s * 1.5));
		}
	}

	private void desenharNavioToken(Graphics2D g2, double px, double py, double s, Color cor, boolean proprio,
			boolean emPorto) {
		Graphics2D tg = (Graphics2D) g2.create();
		try {
			if (emPorto) {
				tg.setColor(new Color(0xF2D08A));
				tg.setStroke(new BasicStroke(1.6f));
				tg.draw(new Ellipse2D.Double(px - s * 1.7, py - s * 1.7, s * 3.4, s * 3.4));
			} else {
				tg.setColor(new Color(127, 211, 239, 150));
				tg.setStroke(new BasicStroke(1.4f));
				double onda = s * 1.8;
				Path2D.Double mar = new Path2D.Double();
				mar.moveTo(px - onda, py + s * 1.2);
				mar.quadTo(px - onda / 2, py + s * 0.7, px, py + s * 1.2);
				mar.quadTo(px + onda / 2, py + s * 1.7, px + onda, py + s * 1.2);
				tg.draw(mar);
			}
			if (proprio) {
				tg.setColor(new Color(255, 255, 255, 80));
				tg.fill(new Ellipse2D.Double(px - s * 1.5, py - s * 1.5, s * 3, s * 3));
				tg.setColor(new Color(0xFFFFFF));
				tg.setStroke(new BasicStroke(1.6f));
				tg.draw(new Ellipse2D.Double(px - s * 1.7, py - s * 1.7, s * 3.4, s * 3.4));
			}
			tg.translate(px, py);
			Path2D.Double casco = new Path2D.Double();
			casco.moveTo(-s, -s * 0.35);
			casco.lineTo(s * 0.55, -s * 0.45);
			casco.lineTo(s, 0);
			casco.lineTo(s * 0.55, s * 0.45);
			casco.lineTo(-s, s * 0.35);
			casco.closePath();
			tg.setColor(cor);
			tg.fill(casco);
			tg.setColor(new Color(0x2B2017));
			tg.setStroke(new BasicStroke(1.1f));
			tg.draw(casco);

			Path2D.Double vela = new Path2D.Double();
			vela.moveTo(-s * 0.15, -s * 0.15);
			vela.lineTo(-s * 0.15, -s * 1.25);
			vela.lineTo(s * 0.55, -s * 0.15);
			vela.closePath();
			tg.setColor(new Color(0xF3EAD4));
			tg.fill(vela);
			tg.setColor(new Color(0x4A321A));
			tg.draw(vela);
		} finally {
			tg.dispose();
		}
	}

	private double[] centroDaZona(String zonaId) {
		if (zonaId == null || zonaId.isBlank()) {
			return null;
		}
		for (int i = 0; i < zonasRender.size(); i++) {
			if (zonasRender.get(i).id().equals(zonaId)) {
				return centroNormalizado(zonaId, i);
			}
		}
		return null;
	}

	private static double[] centroNormalizado(String zonaId, int indice) {
		if (zonaId != null && zonaId.length() > 1 && (zonaId.charAt(0) == 'Z' || zonaId.charAt(0) == 'z')) {
			try {
				int numero = Integer.parseInt(zonaId.substring(1));
				if (numero >= 1 && numero <= TOTAL_ZONAS) {
					return CENTROS_ZONAS[numero - 1];
				}
			} catch (NumberFormatException ignored) {
			}
		}
		return CENTROS_ZONAS[Math.floorMod(indice, TOTAL_ZONAS)];
	}

	private void desenharOndas(Graphics2D g2, int largura, int altura) {
		g2.setColor(COR_ONDA);
		g2.setStroke(new BasicStroke(1f));
		int linhas = 7;
		for (int i = 1; i <= linhas; i++) {
			double y = altura * (i / (double) (linhas + 1));
			Path2D.Double onda = new Path2D.Double();
			onda.moveTo(0, y);
			int passos = 8;
			for (int p = 1; p <= passos; p++) {
				double x0 = largura * ((p - 1) / (double) passos);
				double x1 = largura * (p / (double) passos);
				double amplitude = (p % 2 == 0 ? 6 : -6);
				onda.quadTo((x0 + x1) / 2.0, y + amplitude, x1, y);
			}
			g2.draw(onda);
		}
	}

	private void desenharToken(Graphics2D g2, int largura, int altura) {
		PosicaoRota posicao = posicaoToken();
		double base = Math.min(largura, altura);
		double px = posicao.x() * largura;
		double py = posicao.y() * altura;
		double angulo = Math.atan2(posicao.dy() * altura, posicao.dx() * largura);
		double s = Math.max(8, base * 0.028);

		Graphics2D tg = (Graphics2D) g2.create();
		try {
			tg.setColor(new Color(255, 255, 255, 40));
			tg.fill(new Ellipse2D.Double(px - s * 1.5, py - s * 1.5, s * 3, s * 3));

			tg.translate(px, py);
			tg.rotate(angulo);

			Path2D.Double casco = new Path2D.Double();
			casco.moveTo(-s, -s * 0.35);
			casco.lineTo(s * 0.55, -s * 0.45);
			casco.lineTo(s, 0);
			casco.lineTo(s * 0.55, s * 0.45);
			casco.lineTo(-s, s * 0.35);
			casco.closePath();
			tg.setColor(new Color(0xC9975B));
			tg.fill(casco);
			tg.setColor(new Color(0x4A321A));
			tg.setStroke(new BasicStroke(1.2f));
			tg.draw(casco);

			Path2D.Double vela = new Path2D.Double();
			vela.moveTo(-s * 0.15, -s * 0.15);
			vela.lineTo(-s * 0.15, -s * 1.35);
			vela.lineTo(s * 0.55, -s * 0.15);
			vela.closePath();
			tg.setColor(new Color(0xF3EAD4));
			tg.fill(vela);
			tg.setColor(new Color(0x4A321A));
			tg.draw(vela);
		} finally {
			tg.dispose();
		}
	}

	private static void aplicarHints(Graphics2D g2) {
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
	}
}
