package com.dsg.ui.settings;

import java.awt.Dimension;
import java.awt.LayoutManager;
import java.awt.Rectangle;

import javax.swing.BoxLayout;
import javax.swing.JPanel;
import javax.swing.Scrollable;

/**
 * Painel vertical usado nas seções de configurações que acompanha a largura do
 * viewport do {@link javax.swing.JScrollPane}, evitando rolagem horizontal.
 */
final class SettingsListPanel extends JPanel implements Scrollable {

	/** Identificador de versão para serialização Swing. */
	private static final long serialVersionUID = 1L;

	SettingsListPanel() {
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
	}

	SettingsListPanel(LayoutManager layout) {
		super(layout);
	}

	@Override
	public Dimension getPreferredScrollableViewportSize() {
		return getPreferredSize();
	}

	@Override
	public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
		return 16;
	}

	@Override
	public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
		return Math.max(16, visibleRect.height - 16);
	}

	@Override
	public boolean getScrollableTracksViewportWidth() {
		return true;
	}

	@Override
	public boolean getScrollableTracksViewportHeight() {
		return false;
	}
}
