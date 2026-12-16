package com.dsg.ui.componente;

import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;

import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * Cabeçalho da janela principal, com título padrão ou conteúdo customizado
 * fornecido por um controller.
 */
public class HeaderBar extends JPanel {

	private static final long serialVersionUID = 1L;
	public static final String DEFAULT_TEXT = "Cabeçalho do Aplicativo";

	private final JLabel titleLabel;
	private boolean customContentVisible;
	private String text = DEFAULT_TEXT;

	public HeaderBar() {
		setPreferredSize(new Dimension(800, 50));
		setLayout(new FlowLayout(FlowLayout.LEFT));
		titleLabel = new JLabel(text);
		titleLabel.setFont(new Font("Arial", Font.BOLD, 16));
		add(titleLabel);
		customContentVisible = false;
	}

	public void setText(String text) {
		this.text = normalize(text);
		if (titleLabel != null && !customContentVisible) {
			titleLabel.setText(this.text);
		}
	}

	public String getText() {
		return text;
	}

	public void showContent(JPanel panel) {
		removeAll();
		setPreferredSize(new Dimension(800, 50));
		setLayout(new FlowLayout(FlowLayout.LEFT));
		if (panel != null) {
			add(panel);
		}
		customContentVisible = true;
		revalidate();
		repaint();
	}

	private static String normalize(String value) {
		if (value == null || value.isBlank()) {
			return DEFAULT_TEXT;
		}
		return value.trim();
	}
}
