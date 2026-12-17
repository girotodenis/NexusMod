package com.dsg.ui.componente;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;

import javax.swing.JLayeredPane;
import javax.swing.JPanel;

/**
 * Container central da tela principal com duas camadas: a base (conteúdo
 * central, com ou sem dock) e o overlay ancorado à direita, desenhado por cima
 * sem alterar o tamanho da base.
 *
 * <p>Implementa o layout dos painéis laterais descrito na arquitetura de UI:
 * painéis {@code DOCKED} vivem na camada base (normalmente em um
 * {@code JSplitPane} criado pelo {@code JPanelApp}), reduzindo a largura do
 * conteúdo; painéis {@code OVERLAY} são colocados na camada superior
 * ({@code PALETTE_LAYER}) e ocupam apenas uma faixa à direita, preservando o
 * tamanho da área central. O layout é manual ({@link #doLayout()}) e deve ser
 * manipulado na EDT.</p>
 *
 * @see com.dsg.ui.JPanelApp
 * @see SidePanelHost
 */
public class SidePanelWorkspace extends JLayeredPane {

	private static final long serialVersionUID = 4308104028631876217L;

	/** Largura em pixels da sombra projetada à esquerda do painel overlay. */
	private static final int OVERLAY_SHADOW_WIDTH = 16;
	/** Alfa máximo (0-255) da sombra junto à borda do painel overlay. */
	private static final int OVERLAY_SHADOW_MAX_ALPHA = 90;

	/**
	 * Camada base com o conteúdo central e eventual painel DOCKED.
	 */
	private final JPanel baseLayer = new JPanel(new BorderLayout());
	/**
	 * Camada superior onde os painéis OVERLAY são desenhados sobre o conteúdo.
	 */
	private final JPanel overlayLayer = new JPanel(new BorderLayout());
	/**
	 * Largura atual em pixels da camada overlay.
	 */
	private int overlayWidth;

	/**
	 * Cria o workspace com as camadas base e overlay. A camada base recebe o
	 * conteúdo central (e eventual painel DOCKED) e a camada overlay fica oculta
	 * até que um painel OVERLAY seja aberto.
	 */
	public SidePanelWorkspace() {
		setLayout(null);
		baseLayer.setOpaque(false);
		overlayLayer.setOpaque(false);
		add(baseLayer, DEFAULT_LAYER);
		add(overlayLayer, PALETTE_LAYER);
		overlayLayer.setVisible(false);
	}

	/**
	 * Retorna a camada inferior ({@code DEFAULT_LAYER}), que contém a área central
	 * de conteúdo e o painel DOCKED, quando houver.
	 *
	 * @return o painel da camada base
	 */
	public JPanel getBaseLayer() {
		return baseLayer;
	}

	/**
	 * Retorna a camada superior ({@code PALETTE_LAYER}), usada para painéis
	 * OVERLAY flutuantes ancorados à direita.
	 *
	 * @return o painel da camada overlay
	 */
	public JPanel getOverlayLayer() {
		return overlayLayer;
	}

	/**
	 * Define a largura visível do overlay. Valores negativos são normalizados para
	 * zero. Provoca revalidação e repintura para que {@link #doLayout()} reposicione
	 * a camada. Deve ser chamado na EDT.
	 *
	 * @param width largura desejada do overlay em pixels
	 */
	public void setOverlayWidth(int width) {
		this.overlayWidth = Math.max(0, width);
		revalidate();
		repaint();
	}

	/**
	 * Retorna a largura configurada para o overlay.
	 *
	 * @return largura em pixels (nunca negativa)
	 */
	public int getOverlayWidth() {
		return overlayWidth;
	}

	/**
	 * Desenha a sombra do painel overlay na faixa imediatamente à esquerda dele,
	 * sobre a camada de conteúdo. A sombra é composta por linhas verticais com
	 * alfa decrescente conforme se afasta da borda do painel.
	 *
	 * @param g contexto gráfico do workspace
	 */
	@Override
	public void paint(Graphics g) {
		super.paint(g);
		if (overlayLayer == null || !overlayLayer.isVisible() || overlayWidth <= 0 || getWidth() <= 0) {
			return;
		}
		int visibleWidth = Math.min(overlayWidth, getWidth());
		int overlayLeft = getWidth() - visibleWidth;
		int shadowWidth = Math.min(OVERLAY_SHADOW_WIDTH, overlayLeft);
		if (shadowWidth <= 0) {
			return;
		}
		Graphics2D g2 = (Graphics2D) g.create();
		try {
			int height = getHeight();
			for (int i = 0; i < shadowWidth; i++) {
				int distanceFromPanel = shadowWidth - i;
				double fade = 1.0 - (double) (distanceFromPanel - 1) / shadowWidth;
				int alpha = (int) Math.round(OVERLAY_SHADOW_MAX_ALPHA * fade * fade);
				if (alpha <= 0) {
					continue;
				}
				g2.setColor(new Color(0, 0, 0, alpha));
				g2.fillRect(overlayLeft - shadowWidth + i, 0, 1, height);
			}
		} finally {
			g2.dispose();
		}
	}

	/**
	 * Posiciona manualmente as camadas: a base ocupa toda a área do workspace e o
	 * overlay, quando visível, é ancorado à direita com a largura configurada; se
	 * oculto, recebe largura zero. Chamado pelo gerenciador de layout do Swing
	 * durante o processo de layout na EDT.
	 */
	@Override
	public void doLayout() {
		int width = getWidth();
		int height = getHeight();
		baseLayer.setBounds(0, 0, width, height);
		if (overlayLayer.isVisible()) {
			int visibleWidth = Math.min(Math.max(overlayWidth, 0), width);
			overlayLayer.setBounds(width - visibleWidth, 0, visibleWidth, height);
		} else {
			overlayLayer.setBounds(width, 0, 0, height);
		}
	}
}
