package com.dsg.ui.componente;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import com.dsg.ui.icons.AppLogo;

/**
 * Cabeçalho da janela principal, responsável por exibir o logo e o título
 * padrão do aplicativo ou um conteúdo customizado fornecido por um controller
 * (por meio de {@link #showContent(JPanel)}) na área central e contribuições de plugins
 * ({@link #addContribution(String, String, Component, int)}) no lado direito.
 *
 * <p>O texto padrão é configurável via {@link #setText(String)} — normalmente
 * a partir das preferências de aparência salvas pelo
 * {@link com.dsg.ui.settings.AppearanceSettings} — e é normalizado por
 * {@link #normalize(String)}. Enquanto um conteúdo customizado estiver
 * visível, alterações no texto não afetam o rótulo exibido. As contribuições
 * do lado direito são ordenadas por {@code order} e depois por {@code id} e
 * não são afetadas por {@link #showContent(JPanel)}. Todos os métodos de
 * alteração devem ser chamados na EDT.</p>
 *
 * @see com.dsg.ui.JPanelApp
 */
public class HeaderBar extends JPanel {

	private static final long serialVersionUID = 1L;

	/**
	 * Texto padrão do título do cabeçalho, usado quando nenhuma configuração de
	 * aparência foi definida ou o texto informado é nulo/vazio.
	 */
	public static final String DEFAULT_TEXT = "NexusMod";

	/** Associação interna entre uma contribuição do cabeçalho e o plugin de origem. */
	private record ContributionEntry(String id, String pluginId, Component component, int order) {
	}

	/** Rótulo que exibe o título do cabeçalho. */
	private final JLabel titleLabel;
	/** Área central que hospeda o título padrão ou o conteúdo customizado. */
	private final JPanel centerPanel;
	/** Área direita que hospeda as contribuições de plugins. */
	private final JPanel contributionsPanel;
	/** Contribuições atualmente registradas no cabeçalho. */
	private final List<ContributionEntry> contributions = new ArrayList<>();
	/** Indica se o conteúdo customizado está visível em vez do título padrão. */
	private boolean customContentVisible;
	/** Texto atual do título do cabeçalho. */
	private String text = DEFAULT_TEXT;

	/**
	 * Construtor padrão. Configura o layout {@link BorderLayout} com a área
	 * central (título à esquerda) e a área leste ({@link FlowLayout} alinhado à
	 * direita) para contribuições de plugins.
	 */
	public HeaderBar() {
		setPreferredSize(new Dimension(800, 50));
		setLayout(new BorderLayout());

		centerPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
		centerPanel.setOpaque(false);
		JLabel logoLabel = new JLabel(AppLogo.icon());
		logoLabel.setToolTipText("NexusMod");
		centerPanel.add(logoLabel);
		titleLabel = new JLabel(text);
		titleLabel.setFont(new Font("Arial", Font.BOLD, 16));
		centerPanel.add(titleLabel);
		add(centerPanel, BorderLayout.CENTER);

		contributionsPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
		contributionsPanel.setOpaque(false);
		add(contributionsPanel, BorderLayout.EAST);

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
	 * controller. O painel é exibido na área central do cabeçalho, mantendo as
	 * contribuições do lado direito intactas e visíveis. A flag
	 * {@code customContentVisible} passa a impedir que {@link #setText(String)}
	 * sobrescreva o conteúdo visível.
	 *
	 * <p>Deve ser chamado na EDT.</p>
	 *
	 * @param panel painel customizado a exibir (se {@code null}, a área central
	 *        fica sem conteúdo visível, mas permanece no modo customizado)
	 */
	public void showContent(JPanel panel) {
		centerPanel.removeAll();
		setPreferredSize(new Dimension(800, 50));
		if (panel != null) {
			centerPanel.add(panel);
		}
		customContentVisible = true;
		revalidate();
		repaint();
	}

	/**
	 * Adiciona (ou substitui, pelo mesmo id) uma contribuição no lado direito do
	 * cabeçalho. As contribuições são exibidas ordenadas por {@code order} e
	 * depois por {@code id}.
	 *
	 * <p>Executado na EDT (reagenda via {@link SwingUtilities#invokeLater(Runnable)}
	 * quando chamado fora dela). Valores nulos de {@code id} ou
	 * {@code component} são ignorados.</p>
	 *
	 * @param id        identificador único da contribuição
	 * @param pluginId  plugin de origem (pode ser {@code null})
	 * @param component componente Swing da contribuição
	 * @param order     ordem de exibição (menor primeiro)
	 */
	public void addContribution(String id, String pluginId, Component component, int order) {
		if (id == null || component == null) {
			return;
		}
		runOnEdt(() -> {
			contributions.removeIf(entry -> id.equals(entry.id()));
			contributions.add(new ContributionEntry(id, pluginId, component, order));
			renderContributions();
		});
	}

	/**
	 * Remove do cabeçalho todas as contribuições pertencentes ao plugin
	 * informado.
	 *
	 * <p>Executado na EDT (reagenda via {@link SwingUtilities#invokeLater(Runnable)}
	 * quando chamado fora dela).</p>
	 *
	 * @param pluginId identificador do plugin (ignorado se {@code null})
	 */
	public void removeContributionsByPlugin(String pluginId) {
		if (pluginId == null) {
			return;
		}
		runOnEdt(() -> {
			if (contributions.removeIf(entry -> pluginId.equals(entry.pluginId()))) {
				renderContributions();
			}
		});
	}

	/**
	 * Remove do cabeçalho a contribuição com o identificador informado.
	 *
	 * <p>Executado na EDT (reagenda via {@link SwingUtilities#invokeLater(Runnable)}
	 * quando chamado fora dela).</p>
	 *
	 * @param id identificador da contribuição (ignorado se {@code null})
	 */
	public void removeContribution(String id) {
		if (id == null) {
			return;
		}
		runOnEdt(() -> {
			if (contributions.removeIf(entry -> id.equals(entry.id()))) {
				renderContributions();
			}
		});
	}

	/**
	 * Reconstrói a área direita com as contribuições ordenadas por {@code order}
	 * e depois por {@code id}. Deve ser executado na EDT.
	 */
	private void renderContributions() {
		if (contributionsPanel == null) {
			return;
		}
		contributionsPanel.removeAll();
		List<ContributionEntry> sorted = new ArrayList<>(contributions);
		sorted.sort(Comparator.comparingInt(ContributionEntry::order)
				.thenComparing(ContributionEntry::id));
		for (ContributionEntry entry : sorted) {
			contributionsPanel.add(entry.component());
		}
		contributionsPanel.revalidate();
		contributionsPanel.repaint();
	}

	/**
	 * Executa a tarefa na EDT: diretamente se já estiver nela, ou via
	 * {@link SwingUtilities#invokeLater(Runnable)} caso contrário.
	 *
	 * @param task tarefa a executar
	 */
	private static void runOnEdt(Runnable task) {
		if (SwingUtilities.isEventDispatchThread()) {
			task.run();
		} else {
			SwingUtilities.invokeLater(task);
		}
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
