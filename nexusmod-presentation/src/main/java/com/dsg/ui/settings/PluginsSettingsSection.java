package com.dsg.ui.settings;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.net.URI;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.filechooser.FileNameExtensionFilter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.events.LoadMenuRequested;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginState;
import com.dsg.nexusmod.updates.PluginRelease;
import com.dsg.nexusmod.updates.PluginUpdateStatus;
import com.dsg.ui.AppController;

/**
 * Seção de plugins instalados: instalar local, ativar/desativar, remover,
 * atualizar e fazer rollback.
 */
public class PluginsSettingsSection extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final Logger log = LoggerFactory.getLogger(PluginsSettingsSection.class);

	private final AppController root;
	private final PluginUpdateSection updates;
	private final Runnable refreshAll;
	private final JPanel listPanel;

	public PluginsSettingsSection(AppController root, PluginUpdateSection updates, Runnable refreshAll) {
		this.root = root;
		this.updates = updates;
		this.refreshAll = refreshAll != null ? refreshAll : () -> {
		};
		setLayout(new BorderLayout());

		JButton installButton = new JButton("Instalar plugin...");
		installButton.addActionListener(e -> installPlugin());
		JButton refreshButton = new JButton("Atualizar");
		refreshButton.addActionListener(e -> refreshAll.run());

		JPanel top = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		top.add(installButton);
		top.add(refreshButton);
		add(top, BorderLayout.NORTH);

		listPanel = new JPanel();
		listPanel.setLayout(new javax.swing.BoxLayout(listPanel, javax.swing.BoxLayout.Y_AXIS));
		add(new JScrollPane(listPanel), BorderLayout.CENTER);
	}

	private void installPlugin() {
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("Selecione um plugin (.jar)");
		chooser.setFileFilter(new FileNameExtensionFilter("Arquivos JAR (*.jar)", "jar"));
		if (chooser.showOpenDialog(updates.parentFrame()) == JFileChooser.APPROVE_OPTION) {
			File selected = chooser.getSelectedFile();
			try {
				updates.osgiService().copyInstallBundle(selected.getCanonicalPath());
				updates.notifyInfo("Plugin copiado. A instalação ocorrerá automaticamente.");
			} catch (Exception e2) {
				log.error("Erro ao instalar o plugin selecionado", e2);
				JOptionPane.showMessageDialog(updates.parentFrame(),
						"Erro ao instalar o plugin: " + e2.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
			}
		}
	}

	public void refresh() {
		listPanel.removeAll();
		List<Plugin> plugins = updates.osgiService().availablePlugins();
		if (plugins != null) {
			for (Plugin plugin : plugins) {
				listPanel.add(new PluginRow(plugin));
			}
		}
		listPanel.revalidate();
		listPanel.repaint();
	}

	private void reloadMenus() {
		if (root != null) {
			root.fireEvent(new LoadMenuRequested());
		}
	}

	private class PluginRow extends JPanel {

		private static final long serialVersionUID = 1L;
		private final Plugin plugin;
		private final PluginUpdateStatus status;
		private final PluginUpdateUiModel model;
		private final String originUrl;
		private final JToggleButton toggleButton;
		private final JButton deleteButton;
		private final JButton updateButton;
		private final JButton originButton;
		private final JComboBox<String> rollbackCombo;
		private final JButton rollbackButton;

		PluginRow(Plugin plugin) {
			this.plugin = plugin;
			this.status = updates.readStatus(plugin.getPluginId());
			String pluginId = plugin.getPluginId();
			boolean updating = pluginId != null && pluginId.equals(updates.updatingPluginId.get());
			boolean rollbacking = pluginId != null && pluginId.equals(updates.rollbackingPluginId.get());
			boolean anyOperation = updates.anyOperationInProgress();
			this.model = new PluginUpdateUiModel(status, updates.checkingUpdates.get(), updating, rollbacking,
					anyOperation);
			this.originUrl = resolveOriginUrl();

			setLayout(new GridBagLayout());
			setBorder(BorderFactory.createTitledBorder(plugin.getPluginId()));
			setMaximumSize(new Dimension(Integer.MAX_VALUE, 150));
			setAlignmentX(LEFT_ALIGNMENT);

			GridBagConstraints gbc = new GridBagConstraints();
			gbc.insets = new Insets(4, 6, 4, 6);

			JLabel versionLabel = new JLabel(
					String.format("Versão %s | Estado: %s", plugin.version(), plugin.state()));
			if (status != null) {
				versionLabel.setToolTipText(model.versionSummaryText());
			}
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
			if (originUrl != null) {
				originBtn = new JButton("Origem");
				originBtn.setToolTipText(originUrl);
				originBtn.addActionListener(e -> openOrigin());
				buttons.add(originBtn);
			}
			originButton = originBtn;

			JComboBox<String> rollbackBox = null;
			JButton rollbackBtn = null;
			if (updates.hasService() && model.hasRollbackCandidates()) {
				if (model.isVersionSelectorVisible()) {
					rollbackBox = new JComboBox<>(model.rollbackVersions().toArray(new String[0]));
					rollbackBox.setSelectedIndex(0);
					rollbackBox.setEnabled(model.isRollbackButtonEnabled());
					buttons.add(rollbackBox);
				}
				final JComboBox<String> comboRef = rollbackBox;
				String initialSelection = comboRef == null ? model.singleRollbackVersion()
						: (String) comboRef.getSelectedItem();
				final JButton rollbackBtnRef = new JButton(model.rollbackButtonText(initialSelection));
				rollbackBtnRef.setEnabled(model.isRollbackButtonEnabled());
				rollbackBtnRef.addActionListener(e -> rollbackPlugin(comboRef));
				if (comboRef != null) {
					comboRef.addActionListener(e -> rollbackBtnRef
							.setText(model.rollbackButtonText((String) comboRef.getSelectedItem())));
				}
				rollbackBtn = rollbackBtnRef;
				buttons.add(rollbackBtnRef);
			}
			rollbackCombo = rollbackBox;
			rollbackButton = rollbackBtn;

			JButton updateBtn = null;
			if (updates.hasService()) {
				updateBtn = new JButton(model.updateButtonText());
				updateBtn.setEnabled(model.isUpdateButtonEnabled());
				updateBtn.addActionListener(e -> updatePlugin());
				buttons.add(updateBtn);
			}
			updateButton = updateBtn;

			toggleButton = new JToggleButton(isActive() ? "Desativar" : "Ativar", isActive());
			toggleButton.addActionListener(e -> toggle());
			deleteButton = new JButton("Remover");
			deleteButton.addActionListener(e -> delete());
			buttons.add(toggleButton);
			buttons.add(deleteButton);
			add(buttons, gbc);

			gbc.gridx = 0;
			gbc.gridy = 1;
			gbc.gridwidth = 2;
			gbc.weightx = 1.0;
			gbc.anchor = GridBagConstraints.WEST;
			gbc.fill = GridBagConstraints.HORIZONTAL;
			add(new JLabel(plugin.getDescription() == null ? "" : plugin.getDescription()), gbc);

			if (model.hasBadge() || model.hasError()) {
				JPanel statusPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
				if (model.hasBadge()) {
					JLabel badge = new JLabel(model.badgeText());
					badge.setForeground(new Color(0, 140, 70));
					badge.setFont(badge.getFont().deriveFont(Font.BOLD));
					statusPanel.add(badge);
				}
				if (model.hasError()) {
					JLabel error = new JLabel("Erro: " + model.errorText());
					error.setForeground(new Color(180, 40, 40));
					statusPanel.add(error);
				}
				gbc.gridy = 2;
				add(statusPanel, gbc);
			}
		}

		private String resolveOriginUrl() {
			String homepage = plugin.getHomepage();
			if (homepage != null && !homepage.isBlank()) {
				return homepage.trim();
			}
			if (status != null && status.release() != null) {
				String pageUrl = status.release().pageUrl();
				if (pageUrl != null && !pageUrl.isBlank()) {
					return pageUrl.trim();
				}
			}
			return null;
		}

		private void openOrigin() {
			if (originUrl == null) {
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
				desktop.browse(URI.create(originUrl));
			} catch (Exception ex) {
				log.warn("Não foi possível abrir a origem do plugin {}: {}", plugin.getPluginId(), ex.getMessage());
				updates.showErrorDialog("Não foi possível abrir a página do plugin",
						ex.getMessage() == null ? "Erro desconhecido" : ex.getMessage());
			}
		}

		private void setRowActionsEnabled(boolean enabled) {
			toggleButton.setEnabled(enabled);
			deleteButton.setEnabled(enabled);
			if (updateButton != null) {
				updateButton.setEnabled(enabled && model.isUpdateButtonEnabled());
			}
			if (originButton != null) {
				originButton.setEnabled(enabled);
			}
			if (rollbackButton != null) {
				rollbackButton.setEnabled(enabled && model.isRollbackButtonEnabled());
			}
			if (rollbackCombo != null) {
				rollbackCombo.setEnabled(enabled && model.isRollbackButtonEnabled());
			}
		}

		private void rollbackPlugin(JComboBox<String> combo) {
			if (!updates.hasService() || !model.canRollback()) {
				return;
			}
			String pluginId = plugin.getPluginId();
			String targetVersion = combo != null && combo.getSelectedItem() != null
					? String.valueOf(combo.getSelectedItem()).trim()
					: model.singleRollbackVersion();
			if (targetVersion == null || targetVersion.isBlank()) {
				return;
			}
			String originVersion = model.currentVersion() != null ? model.currentVersion() : plugin.version();
			int confirm = JOptionPane.showConfirmDialog(updates.parentFrame(),
					"Voltar o plugin '" + pluginId + "' da versão " + originVersion
							+ " para a versão " + targetVersion + "?\n"
							+ "O plugin será recarregado e o estado ativo/desativado será preservado.",
					"Voltar plugin", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
			if (confirm != JOptionPane.YES_OPTION) {
				return;
			}
			if (updates.updatingPluginId.get() != null
					|| !updates.rollbackingPluginId.compareAndSet(null, pluginId)) {
				updates.notifyWarning("Já existe uma operação em andamento.");
				return;
			}
			setRowActionsEnabled(false);
			if (rollbackButton != null) {
				rollbackButton.setText(PluginUpdateUiModel.ROLLBACKING_BUTTON_TEXT);
			}

			JProgressBar progressBar = new JProgressBar();
			progressBar.setIndeterminate(true);
			progressBar.setStringPainted(true);
			progressBar.setString("Restaurando...");
			JDialog dialog = createRollbackProgressDialog(pluginId, targetVersion, progressBar);

			CompletableFuture<Void> future;
			try {
				future = updates.service().rollback(pluginId, targetVersion);
			} catch (RuntimeException ex) {
				finishRollback(pluginId, dialog, targetVersion, ex);
				return;
			}
			if (future == null) {
				finishRollback(pluginId, dialog, targetVersion, null);
				return;
			}
			future.whenComplete((ignored, error) -> {
				try {
					SwingUtilities.invokeLater(() -> finishRollback(pluginId, dialog, targetVersion, error));
				} catch (RuntimeException ex) {
					log.warn("Erro ao agendar o término do rollback do plugin {}", pluginId, ex);
				}
			});
			dialog.setVisible(true);
		}

		private JDialog createRollbackProgressDialog(String pluginId, String targetVersion,
				JProgressBar progressBar) {
			JDialog dialog = new JDialog(updates.parentFrame(), "Voltando plugin", true);
			dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
			JPanel content = new JPanel(new BorderLayout(0, 10));
			content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
			content.add(new JLabel("Restaurando o plugin '" + pluginId + "' para a versão "
					+ targetVersion + "..."), BorderLayout.NORTH);
			content.add(progressBar, BorderLayout.CENTER);
			dialog.setContentPane(content);
			dialog.setSize(380, 120);
			dialog.setLocationRelativeTo(updates.parentFrame());
			return dialog;
		}

		private void finishRollback(String pluginId, JDialog dialog, String targetVersion, Throwable error) {
			if (dialog != null) {
				dialog.dispose();
			}
			updates.rollbackingPluginId.compareAndSet(pluginId, null);
			if (error != null) {
				String message = PluginUpdateSection.formatErrorMessage(error);
				updates.showErrorDialog("Erro ao voltar plugin",
						"Falha ao voltar o plugin '" + pluginId + "' para a versão " + targetVersion
								+ ": " + message + "\nA versão atual foi mantida.");
				updates.notifyError("Erro ao voltar o plugin '" + pluginId + "' para " + targetVersion + ": " + message);
			} else {
				String restoredVersion = updates.resolveInstalledVersion(pluginId, targetVersion);
				updates.notifySuccess("Plugin restaurado para " + restoredVersion + ".");
			}
			refreshAll.run();
		}

		private void updatePlugin() {
			if (!updates.hasService() || !model.isUpdateButtonEnabled()) {
				return;
			}
			String pluginId = plugin.getPluginId();
			int confirm = JOptionPane.showConfirmDialog(updates.parentFrame(),
					"Atualizar o plugin '" + pluginId + "' para a versão " + model.latestVersionText() + "?\n"
							+ "O plugin será parado, atualizado e recarregado.",
					"Atualizar plugin", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
			if (confirm != JOptionPane.YES_OPTION) {
				return;
			}
			if (!updates.updatingPluginId.compareAndSet(null, pluginId)) {
				updates.notifyWarning("Já existe uma atualização em andamento.");
				return;
			}
			setRowActionsEnabled(false);
			if (updateButton != null) {
				updateButton.setText(PluginUpdateUiModel.UPDATING_BUTTON_TEXT);
			}

			JProgressBar progressBar = new JProgressBar(0, 100);
			progressBar.setIndeterminate(true);
			progressBar.setStringPainted(true);
			progressBar.setString("Preparando...");
			JDialog dialog = createProgressDialog(pluginId, progressBar);
			String targetVersion = model.latestVersionText();

			CompletableFuture<Void> future;
			try {
				future = updates.service().update(pluginId, progress -> {
					try {
						SwingUtilities.invokeLater(() -> updates.applyProgress(progressBar, progress));
					} catch (RuntimeException ex) {
						log.warn("Erro ao agendar progresso da atualização do plugin {}", pluginId, ex);
					}
				});
			} catch (RuntimeException ex) {
				finishUpdate(pluginId, dialog, targetVersion, ex);
				return;
			}
			if (future == null) {
				finishUpdate(pluginId, dialog, targetVersion, null);
				return;
			}
			future.whenComplete((ignored, error) -> {
				try {
					SwingUtilities.invokeLater(() -> finishUpdate(pluginId, dialog, targetVersion, error));
				} catch (RuntimeException ex) {
					log.warn("Erro ao agendar o término da atualização do plugin {}", pluginId, ex);
				}
			});
			dialog.setVisible(true);
		}

		private JDialog createProgressDialog(String pluginId, JProgressBar progressBar) {
			JDialog dialog = new JDialog(updates.parentFrame(), "Atualizando plugin", true);
			dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
			JPanel content = new JPanel(new BorderLayout(0, 10));
			content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
			content.add(new JLabel("Atualizando o plugin '" + pluginId + "'..."), BorderLayout.NORTH);
			content.add(progressBar, BorderLayout.CENTER);
			dialog.setContentPane(content);
			dialog.setSize(360, 120);
			dialog.setLocationRelativeTo(updates.parentFrame());
			return dialog;
		}

		private void finishUpdate(String pluginId, JDialog dialog, String targetVersion, Throwable error) {
			if (dialog != null) {
				dialog.dispose();
			}
			updates.updatingPluginId.compareAndSet(pluginId, null);
			if (error != null) {
				String message = PluginUpdateSection.formatErrorMessage(error);
				updates.showErrorDialog("Erro ao atualizar o plugin",
						"Falha ao atualizar o plugin '" + pluginId + "': " + message
								+ "\nA versão anterior foi mantida.");
				updates.notifyError("Erro ao atualizar o plugin '" + pluginId + "': " + message);
			} else {
				String newVersion = updates.resolveInstalledVersion(pluginId, targetVersion);
				updates.notifySuccess("Plugin '" + pluginId + "' atualizado para " + newVersion + ".");
			}
			refreshAll.run();
		}

		private boolean isActive() {
			return plugin.state() == PluginState.STARTED;
		}

		private void toggle() {
			String id = plugin.getPluginId();
			if (isActive()) {
				updates.osgiService().disablePlugin(id);
				if (root != null) {
					root.removeMenuByPlugin(id);
				}
			} else {
				updates.osgiService().enablePlugin(id);
			}
			reloadMenus();
			refreshAll.run();
		}

		private void delete() {
			String id = plugin.getPluginId();
			int confirm = JOptionPane.showConfirmDialog(updates.parentFrame(),
					"Remover o plugin '" + id + "' do disco?", "Remover plugin", JOptionPane.YES_NO_OPTION);
			if (confirm == JOptionPane.YES_OPTION) {
				updates.osgiService().deleteBundle(id);
				if (root != null) {
					root.removeMenuByPlugin(id);
				}
				reloadMenus();
				refreshAll.run();
			}
		}
	}
}
