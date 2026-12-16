package com.dsg.ui.componente;

import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;

import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * Cabeçalho da janela principal, responsável por exibir o título padrão do
 * aplicativo ou um conteúdo customizado fornecido por um controller (por meio
 * de {@link #showContent(JPanel)}).
 *
 * <p>O texto padrão é configurável via {@link #setText(String)} — normalmente
 * a partir das preferências de aparência salvas pelo
 * {@link com.dsg.ui.settings.AppearanceSettings} — e é normalizado por
 * {@link #normalize(String)}. Enquanto um conteúdo customizado estiver
 * visível, alterações no texto não afetam o rótulo exibido. Todos os métodos
 * de alteração devem ser chamados na EDT.</p>
 *
 * @see com.dsg.ui.JPanelApp
 */
public class HeaderBar extends JPanel {

	private static final long serialVersionUID = 1L;
	/**
	 * Texto padrão do título do cabeçalho, usado quando nenhuma configuração de
	 * aparência foi definida ou o texto informado é nulo/vazio.
	 */
	public static final String DEFAULT_TEXT = "Cabeçalho do Aplicativo";

	/** Rótulo que exibe o título do cabeçalho. */
	private final JLabel titleLabel;
	/** Indica se o conteúdo customizado está visível em vez do título padrão. */
	private boolean customContentVisible;
	/** Texto atual do título do cabeçalho. */
	private String text = DEFAULT_TEXT;

	/**
	 * Construtor padrão. Configura o tamanho preferido, o layout em linha
	 * ({@link FlowLayout} alinhado à esquerda) e cria o rótulo de título com o
	 * texto padrão {@link #DEFAULT_TEXT}. O estado inicia com conteúdo customizado
	 * desabilitado ({@code customContentVisible = false}).
	 */
	public HeaderBar() {
		setPreferredSize(new Dimension(800, 50));
		setLayout(new FlowLayout(FlowLayout.LEFT));
		titleLabel = new JLabel(text);
		titleLabel.setFont(new Font("Arial", Font.BOLD, 16));
		add(titleLabel);
		customContentVisible = false;
	}

	/**
	 * Define o texto do título padrão do cabeçalho.
	 *
	 * <p>O valor é normalizado por {@link #normalize(String)}; caso o cabeçalho
	 * esteja exibindo um conteúdo customizado ({@link #showContent(JPanel)}), o
	 * rótulo visível não é alterado — apenas o texto armazenado é atualizado para
	 * uso futuro. Deve ser chamado na EDT.</p>
	 *
	 * @param text novo texto do título (nulo ou em branco restaura o padrão)
	 */
	public void setText(String text) {
		this.text = normalize(text);
		if (titleLabel != null && !customContentVisible) {
			titleLabel.setText(this.text);
		}
	}

	/**
	 * Retorna o texto atualmente armazenado para o título do cabeçalho.
	 *
	 * @return o texto normalizado do título (nunca nulo ou em branco)
	 */
	public String getText() {
		return text;
	}

	/**
	 * Substitui o título padrão por um painel customizado fornecido por um
	 * controller. O painel é adicionado ao cabeçalho e a flag
	 * {@code customContentVisible} passa a impedir que {@link #setText(String)}
	 * sobrescreva o conteúdo visível.
	 *
	 * <p>Deve ser chamado na EDT.</p>
	 *
	 * @param panel painel customizado a exibir (se {@code null}, o cabeçalho fica
	 *        sem conteúdo visível, mas permanece no modo customizado)
	 */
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

	/**
	 * Normaliza o texto do título: valores nulos ou em branco são substituídos por
	 * {@link #DEFAULT_TEXT} e os demais são aparados com {@code trim()}.
	 *
	 * @param value texto bruto informado pelo usuário ou configuração
	 * @return texto normalizado, nunca nulo
	 */
	private static String normalize(String value) {
		if (value == null || value.isBlank()) {
			return DEFAULT_TEXT;
		}
		return value.trim();
	}
}
