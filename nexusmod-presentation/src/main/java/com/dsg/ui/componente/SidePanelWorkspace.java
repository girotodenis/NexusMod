package com.dsg.ui.componente;

import java.awt.BorderLayout;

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
