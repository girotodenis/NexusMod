package com.dsg.ui.settings;

import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.updates.PluginRelease;
import com.dsg.nexusmod.updates.PluginUpdateStatus;

/**
 * Seção do catálogo: URL do catálogo, plugins disponíveis e instalação.
 */
public class CatalogSettingsSection extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final Logger log = LoggerFactory.getLogger(CatalogSettingsSection.class);

	private final PluginUpdateSection updates;
	private final Runnable refreshAll;
	private final JPanel listPanel;
	private JTextField catalogUrlField;
	private JButton checkUpdatesButton;

	public CatalogSettingsSection(PluginUpdateSection updates, Runnable refreshAll) {
		this.updates = updates;
		this.refreshAll = refreshAll != null ? refreshAll : () -> {
		};
		setLayout(new BorderLayout());

		if (updates.hasService()) {
			JPanel top = new JPanel(new BorderLayout(0, 4));
			JPanel catalogRow = new JPanel(new BorderLayout(6, 0));
			catalogRow.add(new JLabel("URL do catálogo:"), BorderLayout.WEST);
			catalogUrlField = new JTextField(currentCatalogUrl());
			catalogRow.add(catalogUrlField, BorderLayout.CENTER);
			JPanel catalogButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
			JButton saveUrlButton = new JButton("Salvar URL");
			saveUrlButton.addActionListener(e -> saveCatalogUrl(catalogUrlField.getText()));
			JButton restoreDefaultButton = new JButton("Restaurar padrão");
			restoreDefaultButton.addActionListener(e -> restoreDefaultCatalogUrl());
			catalogButtons.add(saveUrlButton);
			catalogButtons.add(restoreDefaultButton);
			catalogRow.add(catalogButtons, BorderLayout.EAST);
			top.add(catalogRow, BorderLayout.NORTH);

			JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
			checkUpdatesButton = new JButton("Verificar atualizações");
			checkUpdatesButton.addActionListener(e -> checkForUpdates());
			actions.add(checkUpdatesButton);
			top.add(actions, BorderLayout.SOUTH);
			add(top, BorderLayout.NORTH);
		}

		listPanel = new JPanel();
		listPanel.setLayout(new javax.swing.BoxLayout(listPanel, javax.swing.BoxLayout.Y_AXIS));
		add(new JScrollPane(listPanel), BorderLayout.CENTER);
	}

	void syncCatalogUrlField() {
		if (catalogUrlField != null && updates.hasService()) {
			catalogUrlField.setText(currentCatalogUrl());
		}
	}

	private String currentCatalogUrl() {
		if (!updates.hasService()) {
			return "";
		}
		try {
			String url = updates.service().getCatalogUrl();
			return url == null ? "" : url;
		} catch (RuntimeException ex) {
			log.warn("Não foi possível ler a URL do catálogo", ex);
			return "";
		}
	}

	private void saveCatalogUrl(String url) {
		if (!updates.hasService()) {
			return;
		}
		SwingWorker<Void, Void> worker = new SwingWorker<>() {
			@Override
			protected Void doInBackground() {
				updates.service().setCatalogUrl(url);
				return null;
			}

			@Override
			protected void done() {
				try {
					get();
				} catch (InterruptedException ex) {
					Thread.currentThread().interrupt();
					syncCatalogUrlField();
					updates.notifyError("Salvamento da URL do catálogo interrompido.");
					return;
				} catch (ExecutionException ex) {
					syncCatalogUrlField();
					Throwable cause = PluginUpdateSection.unwrap(ex);
					if (cause instanceof IllegalArgumentException) {
						String message = cause.getMessage();
						updates.showErrorDialog("URL do catálogo inválida",
								message == null || message.isBlank() ? "Informe uma URL HTTPS válida." : message);
					} else {
						updates.showErrorDialog("Erro ao salvar URL do catálogo",
								PluginUpdateSection.formatErrorMessage(cause));
					}
					return;
				}
				syncCatalogUrlField();
				updates.notifySuccess("URL do catálogo salva. Verificando atualizações...");
				refreshAll.run();
			}
		};
		worker.execute();
	}

	private void restoreDefaultCatalogUrl() {
		if (!updates.hasService()) {
			return;
		}
		String defaultUrl;
		try {
			defaultUrl = updates.service().defaultCatalogUrl();
		} catch (RuntimeException ex) {
			updates.showErrorDialog("Erro ao restaurar URL padrão",
					PluginUpdateSection.formatErrorMessage(ex));
			return;
		}
		saveCatalogUrl(defaultUrl);
	}

	private void checkForUpdates() {
		if (!updates.hasService() || !updates.checkingUpdates.compareAndSet(false, true)) {
			return;
		}
		setCheckButtonState(true);
		refreshAll.run();
		CompletableFuture<Void> future;
		try {
			future = updates.service().checkForUpdates(true);
		} catch (RuntimeException ex) {
			finishCheck(ex);
			return;
		}
		if (future == null) {
			finishCheck(null);
			return;
		}
		future.whenComplete((ignored, error) -> {
			try {
				SwingUtilities.invokeLater(() -> finishCheck(error));
			} catch (RuntimeException ex) {
				log.warn("Erro ao agendar o término da verificação de atualizações", ex);
			}
		});
	}

	private void finishCheck(Throwable error) {
		updates.checkingUpdates.set(false);
		setCheckButtonState(false);
		if (error != null) {
			String message = PluginUpdateSection.formatErrorMessage(error);
			updates.showErrorDialog("Erro ao verificar atualizações", message);
			updates.notifyError("Erro ao verificar atualizações: " + message);
		} else {
			int count = countAvailableUpdates();
			if (count == 0) {
				updates.notifyInfo("Nenhuma atualização encontrada.");
			} else {
				updates.notifyInfo("Verificação concluída: " + count + " atualização(ões) encontrada(s).");
			}
		}
		refreshAll.run();
	}

	private void setCheckButtonState(boolean checking) {
		if (checkUpdatesButton == null) {
			return;
		}
		checkUpdatesButton.setEnabled(!checking);
		checkUpdatesButton.setText(checking ? "Verificando..." : "Verificar atualizações");
	}

	private int countAvailableUpdates() {
		if (!updates.hasService()) {
			return 0;
		}
		try {
			Map<String, PluginUpdateStatus> statuses = updates.service().statuses();
			if (statuses == null) {
				return 0;
			}
			return (int) statuses.values().stream()
					.filter(status -> status != null && status.updateAvailable())
					.count();
		} catch (RuntimeException ex) {
			log.warn("Não foi possível contar as atualizações disponíveis", ex);
			return 0;
		}
	}

	public void refresh() {
		listPanel.removeAll();
		if (updates.hasService()) {
			Set<String> installedIds = new HashSet<>();
			List<Plugin> plugins = updates.osgiService().availablePlugins();
			if (plugins != null) {
				for (Plugin plugin : plugins) {
					if (plugin.getPluginId() != null) {
						installedIds.add(plugin.getPluginId());
					}
				}
			}
			List<PluginUpdateStatus> catalogItems = new ArrayList<>();
			try {
				Map<String, PluginUpdateStatus> statuses = updates.service().statuses();
				if (statuses != null) {
					for (PluginUpdateStatus status : statuses.values()) {
						if (status != null && status.release() != null
								&& !installedIds.contains(status.pluginId())) {
							catalogItems.add(status);
						}
					}
				}
			} catch (RuntimeException ex) {
				log.warn("Não foi possível listar os plugins disponíveis no catálogo", ex);
			}
			catalogItems.sort(Comparator.comparing(PluginUpdateStatus::pluginId,
					Comparator.nullsLast(String::compareTo)));
			if (!catalogItems.isEmpty()) {
				JLabel catalogTitle = new JLabel("Plugins disponíveis no catálogo");
				catalogTitle.setFont(catalogTitle.getFont().deriveFont(Font.BOLD));
				catalogTitle.setAlignmentX(LEFT_ALIGNMENT);
				catalogTitle.setBorder(BorderFactory.createEmptyBorder(8, 4, 4, 4));
				listPanel.add(catalogTitle);
				for (PluginUpdateStatus status : catalogItems) {
					listPanel.add(new CatalogRow(status.release()));
				}
			}
		}
		listPanel.revalidate();
		listPanel.repaint();
	}

	private class CatalogRow extends JPanel {

		private static final long serialVersionUID = 1L;
		private final PluginRelease release;
		private final JButton installButton;
		private final JButton originButton;

		CatalogRow(PluginRelease release) {
			this.release = release;
			setLayout(new GridBagLayout());
			setBorder(BorderFactory.createTitledBorder(release.pluginId()));
			setMaximumSize(new Dimension(Integer.MAX_VALUE, 150));
			setAlignmentX(LEFT_ALIGNMENT);

			GridBagConstraints gbc = new GridBagConstraints();
			gbc.insets = new Insets(4, 6, 4, 6);

			String displayName = release.name() == null || release.name().isBlank()
					|| release.name().equals(release.pluginId())
							? null
							: release.name();
			String versionText = displayName == null
					? String.format("Versão %s | Não instalado", release.version())
					: String.format("%s | Versão %s | Não instalado", displayName, release.version());
			JLabel versionLabel = new JLabel(versionText);
			gbc.gridx = 0;
			gbc.gridy = 0;
			gbc.weightx = 1.0;
			gbc.anchor = GridBagConstraints.WEST;
			gbc.fill = GridBagConstraints.HORIZONTAL;
			add(versionLabel, gbc);

			gbc.gridx = 1;
			gbc.gridy = 0;
			gbc.weightx = 0;
			gbc.anchor = GridBagConstraints.EAST;
			gbc.fill = GridBagConstraints.NONE;
			JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
			JButton originBtn = null;
			if (release.pageUrl() != null && !release.pageUrl().isBlank()) {
				originBtn = new JButton("Origem");
				originBtn.setToolTipText(release.pageUrl());
				originBtn.addActionListener(e -> openOrigin());
				buttons.add(originBtn);
			}
			originButton = originBtn;
			installButton = new JButton("Instalar");
			installButton.setEnabled(!updates.anyOperationInProgress());
			installButton.addActionListener(e -> install());
			buttons.add(installButton);
			add(buttons, gbc);

			String descriptionText = release.description() == null || release.description().isBlank()
					? (release.notes() == null ? "" : release.notes())
					: release.description();
			gbc.gridx = 0;
			gbc.gridy = 1;
			gbc.gridwidth = 2;
			gbc.weightx = 1.0;
			gbc.anchor = GridBagConstraints.WEST;
			gbc.fill = GridBagConstraints.HORIZONTAL;
			add(new JLabel(descriptionText), gbc);
		}

		private void install() {
			if (!updates.hasService()) {
				return;
			}
			String pluginId = release.pluginId();
			String version = release.version();
			int confirm = JOptionPane.showConfirmDialog(updates.parentFrame(),
					"Instalar o plugin '" + pluginId + "' na versão " + version + "?",
					"Instalar plugin", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
			if (confirm != JOptionPane.YES_OPTION) {
				return;
			}
			if (!updates.installingPluginId.compareAndSet(null, pluginId)) {
				updates.notifyWarning("Já existe uma operação em andamento.");
				return;
			}
			installButton.setEnabled(false);
			installButton.setText("Instalando...");

			JProgressBar progressBar = new JProgressBar(0, 100);
			progressBar.setIndeterminate(true);
			progressBar.setStringPainted(true);
			progressBar.setString("Preparando...");
			JDialog dialog = createInstallProgressDialog(pluginId, version, progressBar);

			CompletableFuture<Void> future;
			try {
				future = updates.service().install(pluginId, progress -> {
					try {
						SwingUtilities.invokeLater(() -> updates.applyProgress(progressBar, progress));
					} catch (RuntimeException ex) {
						log.warn("Erro ao agendar progresso da instalação do plugin {}", pluginId, ex);
					}
				});
			} catch (RuntimeException ex) {
				finishInstall(pluginId, version, dialog, ex);
				return;
			}
			if (future == null) {
				finishInstall(pluginId, version, dialog, null);
				return;
			}
			future.whenComplete((ignored, error) -> {
				try {
					SwingUtilities.invokeLater(() -> finishInstall(pluginId, version, dialog, error));
				} catch (RuntimeException ex) {
					log.warn("Erro ao agendar o término da instalação do plugin {}", pluginId, ex);
				}
			});
			dialog.setVisible(true);
		}

		private JDialog createInstallProgressDialog(String pluginId, String version, JProgressBar progressBar) {
			JDialog dialog = new JDialog(updates.parentFrame(), "Instalando plugin", true);
			dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
			JPanel content = new JPanel(new BorderLayout(0, 10));
			content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
			content.add(new JLabel("Instalando o plugin '" + pluginId + "' na versão " + version + "..."),
					BorderLayout.NORTH);
			content.add(progressBar, BorderLayout.CENTER);
			dialog.setContentPane(content);
			dialog.setSize(380, 120);
			dialog.setLocationRelativeTo(updates.parentFrame());
			return dialog;
		}

		private void finishInstall(String pluginId, String targetVersion, JDialog dialog, Throwable error) {
			if (dialog != null) {
				dialog.dispose();
			}
			updates.installingPluginId.compareAndSet(pluginId, null);
			if (error != null) {
				String message = PluginUpdateSection.formatErrorMessage(error);
				updates.showErrorDialog("Erro ao instalar plugin",
						"Falha ao instalar o plugin '" + pluginId + "': " + message);
				updates.notifyError("Erro ao instalar o plugin '" + pluginId + "': " + message);
			} else {
				updates.notifySuccess("Plugin '" + pluginId + "' instalado na versão " + targetVersion + ".");
			}
			refreshAll.run();
		}

		private void openOrigin() {
			if (release.pageUrl() == null || release.pageUrl().isBlank()) {
				return;
			}
			try {
				if (!Desktop.isDesktopSupported()) {
					throw new UnsupportedOperationException("A área de trabalho não suporta abertura de navegador");
				}
				Desktop desktop = Desktop.getDesktop();
				if (!desktop.isSupported(Desktop.Action.BROWSE)) {
					throw new UnsupportedOperationException("A área de trabalho não suporta abertura de navegador");
				}
				desktop.browse(URI.create(release.pageUrl()));
			} catch (Exception ex) {
				log.warn("Não foi possível abrir a origem do plugin {}: {}", release.pluginId(), ex.getMessage());
				updates.showErrorDialog("Não foi possível abrir a página do plugin",
						ex.getMessage() == null ? "Erro desconhecido" : ex.getMessage());
			}
		}
	}
}
