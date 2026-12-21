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
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * Tabuleiro provisório do Mermar pintado em Java2D. A camada estática (mar e
 * 17 zonas) é cacheada em {@link BufferedImage}; apenas o token do navio é
 * redesenhado a cada quadro.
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

	private final Timer timer;
	private final List<SegmentoRota> segmentosRota;
	private final double perimetroRota;

	private double distanciaPercorrida;
	private BufferedImage cacheMapa;
	private int cacheLargura;
	private int cacheAltura;

	private record SegmentoRota(double ax, double ay, double dx, double dy, double comprimento) {
	}

	record PosicaoRota(double x, double y, double dx, double dy) {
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
			desenharToken(g2, largura, altura);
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
		Font fonteZona = new Font(Font.SANS_SERIF, Font.BOLD, Math.max(10, (int) Math.round(base * 0.020)));
		g2.setFont(fonteZona);
		FontMetrics metrics = g2.getFontMetrics();

		for (int i = 0; i < TOTAL_ZONAS; i++) {
			double cx = CENTROS_ZONAS[i][0] * largura;
			double cy = CENTROS_ZONAS[i][1] * altura;
			Ellipse2D.Double zona = new Ellipse2D.Double(cx - raioX, cy - raioY, raioX * 2, raioY * 2);

			Color preenchimento = (i % 2 == 0 ? COR_ZONA_A : COR_ZONA_B);
			g2.setColor(new Color(preenchimento.getRed(), preenchimento.getGreen(), preenchimento.getBlue(), 165));
			g2.fill(zona);
			g2.setColor(COR_ZONA_BORDA);
			g2.setStroke(new BasicStroke(1.4f));
			g2.draw(zona);

			String rotulo = String.format("Z%02d", i + 1);
			int textoX = (int) Math.round(cx - metrics.stringWidth(rotulo) / 2.0);
			int textoY = (int) Math.round(cy + (metrics.getAscent() - metrics.getDescent()) / 2.0);
			g2.setColor(COR_TEXTO);
			g2.drawString(rotulo, textoX, textoY);
		}

		Font fonteLegenda = new Font(Font.SANS_SERIF, Font.PLAIN, Math.max(9, (int) Math.round(base * 0.018)));
		g2.setFont(fonteLegenda);
		g2.setColor(new Color(230, 244, 250, 180));
		g2.drawString("Mapa placeholder — 17 zonas (Fase 01)", 12, altura - 12);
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
