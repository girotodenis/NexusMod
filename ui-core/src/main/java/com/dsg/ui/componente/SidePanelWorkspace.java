package com.dsg.ui.componente;

import java.awt.BorderLayout;

import javax.swing.JLayeredPane;
import javax.swing.JPanel;

/**
 * Container central da tela principal com duas camadas: a base (conteúdo
 * central, com ou sem dock) e o overlay ancorado à direita, desenhado por cima
 * sem alterar o tamanho da base.
 */
public class SidePanelWorkspace extends JLayeredPane {

	private static final long serialVersionUID = 4308104028631876217L;

	private final JPanel baseLayer = new JPanel(new BorderLayout());
	private final JPanel overlayLayer = new JPanel(new BorderLayout());
	private int overlayWidth;

	public SidePanelWorkspace() {
		setLayout(null);
		baseLayer.setOpaque(false);
		overlayLayer.setOpaque(false);
		add(baseLayer, DEFAULT_LAYER);
		add(overlayLayer, PALETTE_LAYER);
		overlayLayer.setVisible(false);
	}

	public JPanel getBaseLayer() {
		return baseLayer;
	}

	public JPanel getOverlayLayer() {
		return overlayLayer;
	}

	public void setOverlayWidth(int width) {
		this.overlayWidth = Math.max(0, width);
		revalidate();
		repaint();
	}

	public int getOverlayWidth() {
		return overlayWidth;
	}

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
