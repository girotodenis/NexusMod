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
import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.nexusmod.ui.FooterActionDefinition;
import com.dsg.ui.contract.UiAdapters;
import com.dsg.ui.LogViewerDialog;
import com.dsg.ui.icons.AppIcon;
import com.dsg.ui.icons.AppIcons;

/**
 * Rodapé da aplicação: barra de progresso, mensagens, ações contribuídas por
 * plugins, logs e acesso às configurações globais.
 */
public class FooterBar extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final Logger log = LoggerFactory.getLogger(FooterBar.class);
	private static final int FOOTER_ICON_SIZE = 16;

	private final EventBus eventBus;
	private final Supplier<UiHost> rootSupplier;
	private final JProgressBar progressBar;
	private final JLabel infoLabel;
	private final JPanel footerActionsPanel;
	private final List<FooterActionEntry> footerActions = new ArrayList<>();
	private JPopupMenu openFooterPopup;
	private String openFooterPopupActionId;

	private record FooterActionEntry(String id, String pluginId, FooterActionDefinition action) {
	}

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

		JLabel settingsLabel = new JLabel(AppIcons.get(AppIcon.SETTINGS, 16));
		settingsLabel.setCursor(new Cursor(Cursor.HAND_CURSOR));
		settingsLabel.setToolTipText("Configurações globais");
		settingsLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
		settingsLabel.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				FooterBar.this.eventBus.publish(new OpenSettingsRequested());
			}
		});
		gbc.gridx = 4;
		gbc.weightx = 0.01;
		gbc.anchor = GridBagConstraints.EAST;
		gbc.insets = new Insets(0, 0, 0, 10);
		infoPanel.add(settingsLabel, gbc);

		add(infoPanel, BorderLayout.CENTER);

		versionLabel.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				showVersionModal();
			}
		});
		logLabel.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				LogViewerDialog.showLogViewer(infoPanel);
			}
		});

		renderFooterActions();
	}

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

	public void removeFooterAction(String id) {
		runOnEdt(() -> {
			if (removeFooterActionInternal(id)) {
				renderFooterActions();
			}
		});
	}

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

	public void refreshFooterActions() {
		runOnEdt(this::renderFooterActions);
	}

	public JPopupMenu getOpenFooterPopup() {
		return openFooterPopup;
	}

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
			@Override
			public void mouseClicked(MouseEvent e) {
				if (SwingUtilities.isLeftMouseButton(e)) {
					triggerFooterAction(entry, label);
				}
			}
		});
		return label;
	}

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
			@Override
			public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
			}

			@Override
			public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
				clearFooterPopup(popup);
			}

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

	private void clearFooterPopup(JPopupMenu popup) {
		if (openFooterPopup == popup) {
			openFooterPopup = null;
			openFooterPopupActionId = null;
		}
	}

	private void closeFooterPopup() {
		if (openFooterPopup != null) {
			JPopupMenu popup = openFooterPopup;
			openFooterPopup = null;
			openFooterPopupActionId = null;
			popup.setVisible(false);
		}
	}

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

	private static Color blend(Color base, Color accent, float ratio) {
		float inverse = 1f - ratio;
		int red = Math.round(base.getRed() * inverse + accent.getRed() * ratio);
		int green = Math.round(base.getGreen() * inverse + accent.getGreen() * ratio);
		int blue = Math.round(base.getBlue() * inverse + accent.getBlue() * ratio);
		return new Color(Math.min(255, red), Math.min(255, green), Math.min(255, blue));
	}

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

			@Override
			public int getIconWidth() {
				return FOOTER_ICON_SIZE;
			}

			@Override
			public int getIconHeight() {
				return FOOTER_ICON_SIZE;
			}
		};
	}

	private void showVersionModal() {
		JFrame parentFrame = (JFrame) SwingUtilities.getWindowAncestor(this);
		JDialog modal = new JDialog(parentFrame, "Informações da Versão", true);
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

	private static void runOnEdt(Runnable task) {
		if (SwingUtilities.isEventDispatchThread()) {
			task.run();
		} else {
			SwingUtilities.invokeLater(task);
		}
	}
}
