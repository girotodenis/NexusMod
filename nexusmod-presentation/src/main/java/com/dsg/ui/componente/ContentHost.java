package com.dsg.ui.componente;

import java.awt.BorderLayout;

import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.border.MatteBorder;

import com.dsg.ui.util.UIUtils;

/**
 * Área central que hospeda o conteúdo (telas de plugins e telas internas).
 */
public class ContentHost extends JPanel {

	private static final long serialVersionUID = 1L;

	public ContentHost() {
		setBorder(createBorder());
	}

	private static MatteBorder createBorder() {
		return new MatteBorder(2, 0, 2, 0, UIUtils.ajustColor(getDefaultBackground(), -10));
	}

	private static java.awt.Color getDefaultBackground() {
		java.awt.Color background = javax.swing.UIManager.getColor("Panel.background");
		return background != null ? background : java.awt.Color.LIGHT_GRAY;
	}

	public void showContent(JPanel panel) {
		removeAll();
		setLayout(new BorderLayout());
		JScrollPane scrollPane = new JScrollPane(panel);
		scrollPane.setBorder(null);
		scrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scrollPane.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
		add(scrollPane, BorderLayout.CENTER);
		revalidate();
		repaint();
	}

	public void clearContent() {
		removeAll();
		revalidate();
		repaint();
	}
}
