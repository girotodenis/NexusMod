package com.dsg.ui.componente;

import java.awt.BorderLayout;

import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.border.MatteBorder;

import com.dsg.ui.util.UIUtils;

/**
 * Área central da janela principal que hospeda o conteúdo ativo, seja uma tela
 * de plugin, uma tela interna (como o
 * {@link com.dsg.ui.settings.GlobalSettingsController}) ou um
 * aviso temporário.
 *
 * <p>Funciona como um contêiner de troca: {@link #showContent(JPanel)} limpa o
 * conteúdo anterior e insere o novo painel dentro de um {@link JScrollPane}
 * sem borda, com rolagem vertical automática e horizontal desabilitada;
 * {@link #clearContent()} apenas esvazia o host. Uma borda superior e inferior
 * discreta delimita visualmente a área em relação ao cabeçalho e ao rodapé.
 * Deve ser manipulado exclusivamente na EDT.</p>
 *
 * @see com.dsg.ui.JPanelApp
 */
public class ContentHost extends JPanel {

	private static final long serialVersionUID = 1L;

	private static final int VERTICAL_SCROLL_UNIT_INCREMENT = 32;

	/**
	 * Construtor padrão. Cria o painel com o layout definido por
	 * {@link #showContent(JPanel)} e aplica uma borda superior e inferior sutil
	 * derivada da cor de fundo padrão do Look &amp; Feel atual.
	 */
	public ContentHost() {
		setBorder(createBorder());
	}

	/**
	 * Cria a borda decorativa (2 pixels acima e abaixo) usada para delimitar a área
	 * de conteúdo em relação ao cabeçalho e ao rodapé.
	 *
	 * @return uma {@link MatteBorder} baseada na cor de fundo padrão escurecida
	 */
	private static MatteBorder createBorder() {
		return new MatteBorder(2, 0, 2, 0, UIUtils.ajustColor(getDefaultBackground(), -10));
	}

	/**
	 * Obtém a cor de fundo padrão dos painéis no Look &amp; Feel corrente.
	 *
	 * @return a cor {@code Panel.background} do {@link javax.swing.UIManager}, ou
	 *         {@link java.awt.Color#LIGHT_GRAY} quando não definida
	 */
	private static java.awt.Color getDefaultBackground() {
		java.awt.Color background = javax.swing.UIManager.getColor("Panel.background");
		return background != null ? background : java.awt.Color.LIGHT_GRAY;
	}

	/**
	 * Substitui todo o conteúdo atual pelo painel informado, envolvendo-o em um
	 * {@link JScrollPane} sem borda e com rolagem horizontal desabilitada.
	 *
	 * <p>O método limpa os filhos anteriores, recria o layout
	 * {@link BorderLayout}, adiciona o painel rolável no centro e solicita
	 * revalidação e repintura da hierarquia. Deve ser invocado na EDT.</p>
	 *
	 * @param panel painel a ser exibido na área central (não deve ser {@code null})
	 */
	public void showContent(JPanel panel) {
		removeAll();
		setLayout(new BorderLayout());
		JScrollPane scrollPane = new JScrollPane(panel);
		scrollPane.setBorder(null);
		scrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scrollPane.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
		scrollPane.getVerticalScrollBar().setUnitIncrement(VERTICAL_SCROLL_UNIT_INCREMENT);
		add(scrollPane, BorderLayout.CENTER);
		revalidate();
		repaint();
	}

	/**
	 * Remove todo o conteúdo exibido na área central, deixando o painel vazio, e
	 * solicita revalidação e repintura. Deve ser invocado na EDT.
	 */
	public void clearContent() {
		removeAll();
		revalidate();
		repaint();
	}
}
