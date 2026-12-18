package com.dsg.ui.componente;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.font.TextAttribute;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JProgressBar;
import javax.swing.JSeparator;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.OpenObservabilityRequested;
import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.nexusmod.ui.FooterActionDefinition;
import com.dsg.ui.contract.UiAdapters;
import com.dsg.ui.LogViewerDialog;
import com.dsg.ui.icons.AppIcon;
import com.dsg.ui.icons.AppIcons;
import com.dsg.ui.icons.AppLogo;

/**
 * Rodapé da aplicação: barra de progresso, mensagens, ações contribuídas por
 * plugins, logs e acesso às configurações globais.
 *
 * <p>Composição: na parte superior fica a {@link JProgressBar}, atualizada pelo
 * evento {@code Progress} via {@code JPanelApp.updateProgress}. Na linha
 * inferior ficam, da esquerda para a direita, a mensagem de status, o link de
 * versão (abre o diálogo modal de informações), o ícone de logs (abre o
 * {@link LogViewerDialog}), o contêiner de ações contribuídas por plugins
 * ({@link FooterActionDefinition}), o ícone de observabilidade (publica
 * {@link OpenObservabilityRequested}) e o ícone de configurações globais, que
 * publica {@link OpenSettingsRequested} no {@link EventBus}.</p>
 *
 * <p><strong>Registro/desregistro:</strong> ações são registradas com id e
 * plugin de origem em {@link #addFooterAction(FooterActionDefinition, String)};
 * removidas por id ou em massa por plugin no unload. Cada abertura de popup
 * recria os itens a partir de {@code action().items()}, de modo que o menu
 * reflete o estado atual; o realce de ações ativas depende de
 * {@link #refreshFooterActions()}.</p>
 *
 * <p><strong>Threads:</strong> operações de UI são despachadas para a EDT com
 * {@code runOnEdt} / {@code SwingUtilities.invokeLater}; não há estado
 * compartilhado fora da EDT.</p>
 *
 * @see FooterActionDefinition
 * @see com.dsg.ui.JPanelApp
 */
public class FooterBar extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final Logger log = LoggerFactory.getLogger(FooterBar.class);
	private static final int FOOTER_ICON_SIZE = 16;

	/** Barramento de eventos usado para observar alterações nas ações de rodapé. */
	private EventBus eventBus;
	/** Fornece o {@link UiHost} raiz para resolver o host corrente. */
	private final Supplier<UiHost> rootSupplier;
	/** Barra de progresso exibida na região central do rodapé. */
	private final JProgressBar progressBar;
	/** Rótulo informativo exibido no rodapé. */
	private final JLabel infoLabel;
	/** Painel que contém os botões das ações contribuídas. */
	private final JPanel footerActionsPanel;
	/** Ações atualmente registradas no rodapé. */
	private final List<FooterActionEntry> footerActions = new ArrayList<>();
	/** Popup de ação atualmente aberto, ou {@code null} quando nenhum está aberto. */
	private JPopupMenu openFooterPopup;
	/** Identificador da ação associada ao popup aberto. */
	private String openFooterPopupActionId;

	/**
	 * Associação interna entre uma ação de rodapé e o plugin que a contribuiu,
	 * permitindo remover ações em massa no unload do plugin.
	 */
	private record FooterActionEntry(String id, String pluginId, FooterActionDefinition action) {
	}

	/**
	 * Cria o rodapé, montando a barra de progresso, o rótulo de mensagem, o link
	 * de versão, o ícone de logs, o contêiner de ações contribuídas, o ícone de
	 * observabilidade e o ícone de configurações globais, além de registrar os
	 * listeners de clique.
	 *
	 * <p>Deve ser construído na EDT. O {@code rootSupplier} é consultado sob
	 * demanda no momento de executar uma ação ou montar um menu de popup.</p>
	 *
	 * @param eventBus barramento de eventos usado para publicar
	 *        {@link OpenSettingsRequested}
	 * @param rootSupplier fornecedor do {@link UiHost} raiz (se {@code null}, usa
	 *        um fornecedor que retorna {@code null})
	 */
	public FooterBar(EventBus eventBus, Supplier<UiHost> rootSupplier) {
		this.eventBus = eventBus;
		this.rootSupplier = rootSupplier != null ? rootSupplier : () -> null;
		setPreferredSize(new Dimension(800, 30));
		setLayout(new BorderLayout());

		progressBar = new JProgressBar(0, 100);
		progressBar.setValue(0);
		progressBar.setStringPainted(true);
		progressBar.setVisible(false);
		progressBar.setPreferredSize(new Dimension(800, 10));
		add(progressBar, BorderLayout.NORTH);

		JPanel infoPanel = new JPanel(new GridBagLayout());
		GridBagConstraints gbc = new GridBagConstraints();

		infoLabel = new JLabel();
		infoLabel.setFont(new Font("Arial", Font.PLAIN, 12));
		gbc.gridx = 0;
		gbc.gridy = 0;
		gbc.weightx = 0.9;
		gbc.fill = GridBagConstraints.HORIZONTAL;
		gbc.anchor = GridBagConstraints.WEST;
		gbc.insets = new Insets(0, 10, 0, 0);
		infoPanel.add(infoLabel, gbc);

		JLabel versionLabel = new JLabel("Versão 1.0");
		versionLabel.setFont(new Font("Arial", Font.PLAIN, 12));
		versionLabel.setForeground(Color.BLUE);
		versionLabel.setCursor(new Cursor(Cursor.HAND_CURSOR));
		versionLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
		versionLabel.setFont(versionLabel.getFont().deriveFont(
				Collections.singletonMap(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON)));
		gbc.gridx = 1;
		gbc.weightx = 0.01;
		gbc.anchor = GridBagConstraints.EAST;
		infoPanel.add(versionLabel, gbc);

		JLabel logLabel = new JLabel(AppIcons.get(AppIcon.LOGS, 16));
		logLabel.setCursor(new Cursor(Cursor.HAND_CURSOR));
		logLabel.setToolTipText("Logs");
		logLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
		gbc.gridx = 2;
		gbc.weightx = 0.01;
		gbc.anchor = GridBagConstraints.EAST;
		gbc.insets = new Insets(0, 0, 0, 10);
		infoPanel.add(logLabel, gbc);

		footerActionsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		footerActionsPanel.setOpaque(false);
		gbc.gridx = 3;
		gbc.weightx = 0.01;
		gbc.anchor = GridBagConstraints.EAST;
		gbc.insets = new Insets(0, 0, 0, 0);
		infoPanel.add(footerActionsPanel, gbc);

		JLabel observabilityLabel = new JLabel(AppIcons.get(AppIcon.TOOLS, FOOTER_ICON_SIZE));
		observabilityLabel.setCursor(new Cursor(Cursor.HAND_CURSOR));
		observabilityLabel.setToolTipText("Observabilidade");
		observabilityLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
		observabilityLabel.addMouseListener(new MouseAdapter() {
			/**
			 * Publica um {@link OpenObservabilityRequested} no barramento de eventos quando o
			 * ícone de observabilidade é clicado.
			 *
			 * @param e evento de mouse
			 */
			@Override
			public void mouseClicked(MouseEvent e) {
				FooterBar.this.eventBus.publish(new OpenObservabilityRequested());
			}
		});
		gbc.gridx = 4;
		gbc.weightx = 0.01;
		gbc.anchor = GridBagConstraints.EAST;
		gbc.insets = new Insets(0, 0, 0, 10);
		infoPanel.add(observabilityLabel, gbc);

		JLabel settingsLabel = new JLabel(AppIcons.get(AppIcon.SETTINGS, 16));
		settingsLabel.setCursor(new Cursor(Cursor.HAND_CURSOR));
		settingsLabel.setToolTipText("Configurações globais");
		settingsLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
		settingsLabel.addMouseListener(new MouseAdapter() {
			/**
			 * Publica um {@link OpenSettingsRequested} no barramento de eventos quando o
			 * ícone de configurações globais é clicado.
			 *
			 * @param e evento de mouse
			 */
			@Override
			public void mouseClicked(MouseEvent e) {
				FooterBar.this.eventBus.publish(new OpenSettingsRequested());
			}
		});
		gbc.gridx = 5;
		gbc.weightx = 0.01;
		gbc.anchor = GridBagConstraints.EAST;
		gbc.insets = new Insets(0, 0, 0, 10);
		infoPanel.add(settingsLabel, gbc);

		add(infoPanel, BorderLayout.CENTER);

		versionLabel.addMouseListener(new MouseAdapter() {
			/**
			 * Abre o diálogo de informações da versão.
			 *
			 * @param e evento de mouse
			 */
			@Override
			public void mouseClicked(MouseEvent e) {
				showVersionModal();
			}
		});
		logLabel.addMouseListener(new MouseAdapter() {
			/**
			 * Abre o visualizador de logs da aplicação.
			 *
			 * @param e evento de mouse
			 */
			@Override
			public void mouseClicked(MouseEvent e) {
				LogViewerDialog.showLogViewer(infoPanel);
			}
		});

		renderFooterActions();
	}

	/**
	 * Define o barramento de eventos usado pelos ícones do rodapé. Deve ser
	 * chamado na EDT.
	 *
	 * @param eventBus novo barramento (valores {@code null} são ignorados)
	 */
	public void setEventBus(EventBus eventBus) {
		if (eventBus != null) {
			this.eventBus = eventBus;
		}
	}

	/**
	 * Atualiza a mensagem de status e a barra de progresso. Quando {@code value} é
	 * maior que zero a barra é exibida com o percentual; quando é zero (ou
	 * negativo) a barra é ocultada. Executado normalmente na EDT (evento
	 * {@link com.dsg.nexusmod.model.Progress}).
	 *
	 * @param value percentual de progresso (0 a 100)
	 * @param message mensagem exibida à esquerda
	 */
	public void updateProgress(int value, String message) {
		infoLabel.setText(message);
		if (value > 0) {
			progressBar.setValue(value);
			progressBar.setVisible(true);
		} else {
			progressBar.setVisible(false);
		}
		revalidate();
		repaint();
	}

	/**
	 * Registra uma ação de rodapé, substituindo qualquer ação pré-existente com o
	 * mesmo identificador.
	 *
	 * @param action definição da ação (ignorada se {@code null})
	 * @param pluginId plugin de origem (pode ser {@code null})
	 */
	public void addFooterAction(FooterActionDefinition action, String pluginId) {
		if (action == null) {
			return;
		}
		runOnEdt(() -> {
			String id = action.id();
			removeFooterActionInternal(id);
			footerActions.add(new FooterActionEntry(id, pluginId, action));
			renderFooterActions();
		});
	}

	/**
	 * Remove a ação de rodapé com o identificador informado e re-renderiza a barra
	 * quando havia algo a remover. Executado na EDT.
	 *
	 * @param id identificador da ação
	 */
	public void removeFooterAction(String id) {
		runOnEdt(() -> {
			if (removeFooterActionInternal(id)) {
				renderFooterActions();
			}
		});
	}

	/**
	 * Remove todas as ações contribuídas pelo plugin informado, fechando o popup
	 * aberto caso ele pertença a uma das ações removidas. Executado na EDT.
	 *
	 * @param pluginId identificador do plugin (ignorado se {@code null})
	 */
	public void removeFooterActionsByPlugin(String pluginId) {
		if (pluginId == null) {
			return;
		}
		runOnEdt(() -> {
			boolean removed = false;
			List<FooterActionEntry> toRemove = new ArrayList<>();
			for (FooterActionEntry entry : footerActions) {
				if (pluginId.equals(entry.pluginId())) {
					toRemove.add(entry);
				}
			}
			for (FooterActionEntry entry : toRemove) {
				if (entry.id() != null && entry.id().equals(openFooterPopupActionId)) {
					closeFooterPopup();
				}
				footerActions.remove(entry);
				removed = true;
			}
			if (removed) {
				renderFooterActions();
			}
		});
	}

	/**
	 * Recalcula e repinta as ações do rodapé na EDT, refletindo eventuais mudanças
	 * de estado (como {@code active()}).
	 */
	public void refreshFooterActions() {
		runOnEdt(this::renderFooterActions);
	}

	/**
	 * Retorna o popup de ação de rodapé atualmente aberto.
	 *
	 * @return o popup aberto, ou {@code null}
	 */
	public JPopupMenu getOpenFooterPopup() {
		return openFooterPopup;
	}

	/**
	 * Remove internamente as entradas com o id informado, fechando o popup quando
	 * ele pertence a uma delas. Não re-renderiza.
	 *
	 * @param id identificador da ação (se {@code null}, remove entradas sem id)
	 * @return {@code true} se ao menos uma entrada foi removida
	 */
	private boolean removeFooterActionInternal(String id) {
		List<FooterActionEntry> toRemove = new ArrayList<>();
		for (FooterActionEntry entry : footerActions) {
			if (id == null ? entry.id() == null : id.equals(entry.id())) {
				toRemove.add(entry);
			}
		}
		if (toRemove.isEmpty()) {
			return false;
		}
		if (openFooterPopupActionId != null
				&& (id == null ? openFooterPopupActionId == null : openFooterPopupActionId.equals(id))) {
			closeFooterPopup();
		}
		footerActions.removeAll(toRemove);
		return true;
	}

	/**
	 * Reconstrói a fileira de ícones de ações do rodapé, ordenada por
	 * {@code action().order()}. Garante execução na EDT (reagenda via
	 * {@link SwingUtilities#invokeLater(Runnable)} se necessário) e fecha qualquer
	 * popup aberto antes de recriar os componentes.
	 */
	private void renderFooterActions() {
		if (!SwingUtilities.isEventDispatchThread()) {
			SwingUtilities.invokeLater(this::renderFooterActions);
			return;
		}
		closeFooterPopup();
		if (footerActionsPanel == null) {
			return;
		}
		footerActionsPanel.removeAll();
		List<FooterActionEntry> sorted = new ArrayList<>(footerActions);
		sorted.sort(Comparator.comparingInt(entry -> entry.action().order()));
		for (FooterActionEntry entry : sorted) {
			footerActionsPanel.add(createFooterActionComponent(entry));
		}
		footerActionsPanel.revalidate();
		footerActionsPanel.repaint();
	}

	/**
	 * Cria o ícone clicável de uma ação de rodapé, com dica de ferramenta e
	 * destaque visual quando {@code action().active()} é verdadeiro.
	 *
	 * @param entry associação da ação ao plugin
	 * @return o rótulo clicável representando a ação
	 */
	private JLabel createFooterActionComponent(FooterActionEntry entry) {
		JLabel label = new JLabel(normalizeFooterIcon(UiAdapters.icon(entry.action().iconDescription(), null)));
		label.setToolTipText(entry.action().tooltip());
		label.setCursor(new Cursor(Cursor.HAND_CURSOR));
		label.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
		if (entry.action().active()) {
			label.setOpaque(true);
			label.setBackground(activeFooterBackground());
		}
		label.addMouseListener(new MouseAdapter() {
			/**
			 * Dispara a ação de rodapé associada a este ícone em cliques com o botão
			 * esquerdo.
			 *
			 * @param e evento de mouse
			 */
			@Override
			public void mouseClicked(MouseEvent e) {
				if (SwingUtilities.isLeftMouseButton(e)) {
					triggerFooterAction(entry, label);
				}
			}
		});
		return label;
	}

	/**
	 * Executa o comportamento de uma ação de rodapé ao ser clicada: se a ação
	 * define itens, abre o menu popup; caso contrário, invoca {@code onAction(host)}
	 * com o host raiz. Executa na EDT e captura exceções para evitar quebrar a UI.
	 *
	 * @param entry associação da ação ao plugin
	 * @param anchor componente usado como âncora do popup
	 */
	private void triggerFooterAction(FooterActionEntry entry, JLabel anchor) {
		if (!SwingUtilities.isEventDispatchThread()) {
			SwingUtilities.invokeLater(() -> triggerFooterAction(entry, anchor));
			return;
		}
		try {
			List<FooterActionDefinition.Item> items = entry.action().items();
			if (items != null && !items.isEmpty()) {
				showFooterPopup(entry, anchor, items);
			} else {
				UiHost root = rootSupplier.get();
				if (root != null) {
					entry.action().onAction(root);
				}
			}
		} catch (RuntimeException e) {
			log.error("Erro ao executar ação de rodapé {}", entry.id(), e);
		}
	}

	/**
	 * Constrói e exibe o menu popup com os itens da ação de rodapé (incluindo
	 * separadores e itens desabilitados) ancorado acima do ícone, registrando
	 * listeners para limpar o estado interno ao fechar.
	 *
	 * @param entry associação da ação ao plugin
	 * @param anchor componente âncora do popup
	 * @param items itens definidos pela ação
	 */
	private void showFooterPopup(FooterActionEntry entry, JLabel anchor, List<FooterActionDefinition.Item> items) {
		closeFooterPopup();
		JPopupMenu popup = new JPopupMenu();
		UiHost root = rootSupplier.get();
		for (FooterActionDefinition.Item item : items) {
			if (item == null) {
				continue;
			}
			if (item.isSeparator()) {
				popup.add(new JSeparator());
				continue;
			}
			JMenuItem menuItem = new JMenuItem(item.text(), UiAdapters.icon(item.iconDescription(), null));
			menuItem.setEnabled(item.enabled());
			if (item.enabled() && item.action() != null) {
				menuItem.addActionListener(e -> item.action().accept(root));
			}
			popup.add(menuItem);
		}
		popup.addPopupMenuListener(new PopupMenuListener() {
			/**
			 * Hook de ciclo de vida do popup; não requer ação.
			 *
			 * @param e evento do popup
			 */
			@Override
			public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
			}

			/**
			 * Limpa as referências internas do popup quando ele se torna invisível.
			 *
			 * @param e evento do popup
			 */
			@Override
			public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
				clearFooterPopup(popup);
			}

			/**
			 * Limpa as referências internas do popup quando ele é cancelado.
			 *
			 * @param e evento do popup
			 */
			@Override
			public void popupMenuCanceled(PopupMenuEvent e) {
				clearFooterPopup(popup);
			}
		});
		openFooterPopup = popup;
		openFooterPopupActionId = entry.id();
		if (anchor.isShowing()) {
			popup.show(anchor, 0, -popup.getPreferredSize().height);
		} else {
			popup.setVisible(true);
		}
	}

	/**
	 * Limpa as referências internas do popup quando ele é fechado ou cancelado,
	 * somente se corresponder ao popup atualmente registrado.
	 *
	 * @param popup popup que está sendo fechado
	 */
	private void clearFooterPopup(JPopupMenu popup) {
		if (openFooterPopup == popup) {
			openFooterPopup = null;
			openFooterPopupActionId = null;
		}
	}

	/**
	 * Fecha o popup de rodapé atualmente aberto, se houver, e limpa as referências
	 * internas. Deve ser chamado na EDT.
	 */
	private void closeFooterPopup() {
		if (openFooterPopup != null) {
			JPopupMenu popup = openFooterPopup;
			openFooterPopup = null;
			openFooterPopupActionId = null;
			popup.setVisible(false);
		}
	}

	/**
	 * Calcula a cor de destaque do ícone de uma ação ativa, misturando o fundo do
	 * painel com a cor de acento do Look &amp; Feel.
	 *
	 * @return cor de fundo para ações ativas
	 */
	private Color activeFooterBackground() {
		Color base = footerActionsPanel != null ? footerActionsPanel.getBackground() : null;
		if (base == null) {
			base = UIManager.getColor("Panel.background");
		}
		if (base == null) {
			base = Color.LIGHT_GRAY;
		}
		Color accent = UIManager.getColor("Component.accentColor");
		if (accent == null) {
			accent = UIManager.getColor("List.selectionBackground");
		}
		if (accent == null) {
			accent = new Color(70, 130, 180);
		}
		return blend(base, accent, 0.25f);
	}

	/**
	 * Interpola linearmente duas cores com saturação em 255.
	 *
	 * @param base cor de fundo
	 * @param accent cor de destaque
	 * @param ratio proporção do destaque (0.0 a 1.0)
	 * @return nova cor resultante
	 */
	private static Color blend(Color base, Color accent, float ratio) {
		float inverse = 1f - ratio;
		int red = Math.round(base.getRed() * inverse + accent.getRed() * ratio);
		int green = Math.round(base.getGreen() * inverse + accent.getGreen() * ratio);
		int blue = Math.round(base.getBlue() * inverse + accent.getBlue() * ratio);
		return new Color(Math.min(255, red), Math.min(255, green), Math.min(255, blue));
	}

	/**
	 * Normaliza um ícone para o tamanho padrão do rodapé ({@code FOOTER_ICON_SIZE}),
	 * usando o ícone de plugins quando {@code icon} é nulo e envolvendo em um ícone
	 * escalável quando as dimensões diferem.
	 *
	 * @param icon ícone original (pode ser {@code null})
	 * @return ícone quadrado de tamanho padrão
	 */
	private static Icon normalizeFooterIcon(Icon icon) {
		if (icon == null) {
			return AppIcons.get(AppIcon.PLUGINS, FOOTER_ICON_SIZE);
		}
		int width = icon.getIconWidth();
		int height = icon.getIconHeight();
		if (width <= 0 || height <= 0) {
			return icon;
		}
		if (width == FOOTER_ICON_SIZE && height == FOOTER_ICON_SIZE) {
			return icon;
		}
		return new Icon() {
			/**
			 * Desenha o ícone original escalado para o tamanho padrão do rodapé.
			 *
			 * @param c componente que está sendo pintado
			 * @param g contexto gráfico
			 * @param x coordenada horizontal
			 * @param y coordenada vertical
			 */
			@Override
			public void paintIcon(Component c, Graphics g, int x, int y) {
				Graphics2D g2 = (Graphics2D) g.create();
				try {
					g2.translate(x, y);
					g2.scale(FOOTER_ICON_SIZE / (double) width, FOOTER_ICON_SIZE / (double) height);
					icon.paintIcon(c, g2, 0, 0);
				} finally {
					g2.dispose();
				}
			}

			/**
			 * Retorna a largura normalizada do ícone.
			 *
			 * @return {@code FOOTER_ICON_SIZE}
			 */
			@Override
			public int getIconWidth() {
				return FOOTER_ICON_SIZE;
			}

			/**
			 * Retorna a altura normalizada do ícone.
			 *
			 * @return {@code FOOTER_ICON_SIZE}
			 */
			@Override
			public int getIconHeight() {
				return FOOTER_ICON_SIZE;
			}
		};
	}

	/**
	 * Abre um diálogo modal com informações de versão do aplicativo. Executado na
	 * EDT a partir do clique no link de versão.
	 */
	private void showVersionModal() {
		JFrame parentFrame = (JFrame) SwingUtilities.getWindowAncestor(this);
		JDialog modal = new JDialog(parentFrame, "Informações da Versão", true);
		AppLogo.applyTo(modal);
		modal.setSize(800, 600);
		modal.setLocationRelativeTo(parentFrame);
		modal.setLayout(new BorderLayout());
		modal.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

		JPanel header = new JPanel(new FlowLayout(FlowLayout.CENTER));
		JLabel titleLabel = new JLabel("Informações da Versão");
		titleLabel.setFont(new Font("Arial", Font.BOLD, 18));
		header.add(titleLabel);
		modal.add(header, BorderLayout.NORTH);

		JPanel content = new JPanel(new BorderLayout());
		content.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
		javax.swing.JTextArea infoArea = new javax.swing.JTextArea();
		infoArea.setEditable(false);
		infoArea.setLineWrap(true);
		infoArea.setWrapStyleWord(true);
		infoArea.setText("Versão 1.0\n\nDesenvolvido por: Sua Empresa\nData de lançamento: 01/01/2023\n\n"
				+ "Descrição:\nEste é um aplicativo Java Swing desenvolvido para...\n\n"
				+ "Novidades desta versão:\n- Recurso 1\n- Recurso 2\n- Correção de bugs");
		content.add(new javax.swing.JScrollPane(infoArea), BorderLayout.CENTER);
		modal.add(content, BorderLayout.CENTER);

		JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		JButton closeButton = new JButton("Fechar");
		closeButton.addActionListener(e -> modal.dispose());
		footer.add(closeButton);
		modal.add(footer, BorderLayout.SOUTH);
		modal.setResizable(false);
		modal.setVisible(true);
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
}
