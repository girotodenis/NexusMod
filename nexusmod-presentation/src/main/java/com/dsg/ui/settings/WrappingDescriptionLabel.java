package com.dsg.ui.settings;

import javax.swing.JLabel;
import javax.swing.SwingConstants;

/**
 * Rótulo de descrição com quebra de linha automática: o texto HTML é
 * reconstruído com a largura disponível para não expandir o painel na
 * horizontal.
 */
final class WrappingDescriptionLabel extends JLabel {

	/** Identificador de versão para serialização Swing. */
	private static final long serialVersionUID = 1L;
	/** Texto original sem formatação HTML. */
	private final String plainText;
	/** Largura usada atualmente na formatação HTML. */
	private int renderedWidth = 200;

	WrappingDescriptionLabel(String text) {
		this.plainText = text == null ? "" : text;
		setVerticalAlignment(SwingConstants.TOP);
		setText(plainText.isBlank() ? "" : formatHtml());
	}

	/**
	 * Atualiza a largura de quebra do texto.
	 *
	 * @param width largura disponível em pixels
	 */
	void setAvailableWidth(int width) {
		if (plainText.isBlank()) {
			return;
		}
		int target = Math.max(120, width);
		if (Math.abs(target - renderedWidth) < 8) {
			return;
		}
		renderedWidth = target;
		setText(formatHtml());
	}

	/**
	 * Formata o texto como HTML com a largura atual.
	 *
	 * @return conteúdo HTML com quebra automática
	 */
	private String formatHtml() {
		String escaped = plainText.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
				.replace("\r\n", "\n").replace("\r", "\n").replace("\n", "<br>");
		return "<html><body style='width:" + renderedWidth + "px'>" + escaped + "</body></html>";
	}
}
