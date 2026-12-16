package com.dsg.ui.settings;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.RuntimeMXBean;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.JToggleButton;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import javax.swing.filechooser.FileNameExtensionFilter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.events.LoadMenuRequested;
import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginState;
import com.dsg.nexusmod.ui.lifecycle.OnChange;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnHide;
import com.dsg.nexusmod.ui.lifecycle.OnInit;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.TaskNotificationType;
import com.dsg.nexusmod.updates.DownloadProgress;
import com.dsg.nexusmod.updates.PluginRelease;
import com.dsg.nexusmod.updates.PluginUpdateException;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateStatus;
import com.dsg.ui.AppController;
import com.dsg.ui.theme.ThemeManager;

/**
 * Tela de configurações globais do sistema. Consolida: gerenciamento de
 * plugins (instalar, ativar/desativar, remover), temas, observabilidade do
 * sistema e seções de configuração contribuídas por plugins.
 */
public class GlobalSettingsController implements ControllerContent<JPanel> {

	private static final Logger log = LoggerFactory.getLogger(GlobalSettingsController.class);

	private final AppController root;
	private final OSGiFramework osgiService;
	private final SettingsService settingsService;
	private final ThemeManager themeManager;
	private final PluginUpdateService pluginUpdateService;
	private final PluginUpdateNotificationTracker notificationTracker;

	private JPanel panel;
	private CardLayout cardLayout;
	private JPanel cardPanel;
	private DefaultListModel<String> sectionModel;
	private JList<String> sectionList;
	private final Map<String, String> titleToCardKey = new LinkedHashMap<>();

	private PluginsPanel pluginsPanel;
	private SystemPanel systemPanel;

	private final AtomicBoolean checkingUpdates = new AtomicBoolean(false);
	private final AtomicReference<String> updatingPluginId = new AtomicReference<>();
	private final AtomicReference<String> installingPluginId = new AtomicReference<>();
	private final AtomicReference<String> rollbackingPluginId = new AtomicReference<>();
	private boolean updateListenerRegistered;
	private final Consumer<PluginUpdateStatus> updateStatusListener;
	private JTextField catalogUrlField;
	private JButton checkUpdatesButton;

	public GlobalSettingsController(AppController root, OSGiFramework osgiService, SettingsService settingsService,
			ThemeManager themeManager) {
		this(root, osgiService, settingsService, themeManager, null);
	}

	public GlobalSettingsController(AppController root, OSGiFramework osgiService, SettingsService settingsService,
			ThemeManager themeManager, PluginUpdateService pluginUpdateService) {
		this.root = root;
		this.osgiService = osgiService;
		this.settingsService = settingsService;
		this.themeManager = themeManager;
		this.pluginUpdateService = pluginUpdateService;
		this.notificationTracker = new PluginUpdateNotificationTracker(settingsService);
		this.updateStatusListener = status -> {
			try {
				SwingUtilities.invokeLater(() -> {
					try {
						if (!updateListenerRegistered) {
							return;
						}
						notifyAvailableUpdate(status);
						if (pluginsPanel != null) {
							pluginsPanel.refresh();
						}
					} catch (RuntimeException ex) {
						log.warn("Erro ao atualizar a lista de plugins após notificação", ex);
					}
				});
			} catch (RuntimeException ex) {
				log.warn("Erro ao agendar atualização da lista de plugins", ex);
			}
		};
	}

	public PluginUpdateService getPluginUpdateService() {
		return pluginUpdateService;
	}

	@Override
	public JPanel getPanel() {
		if (panel == null) {
			build();
		}
		return panel;
	}

	private void build() {
		panel = new JPanel(new BorderLayout(10, 0));
		panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

		sectionModel = new DefaultListModel<>();
		sectionList = new JList<>(sectionModel);
		sectionList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		sectionList.setFixedCellHeight(36);
		sectionList.setFont(new Font("Arial", Font.PLAIN, 14));

		JScrollPane listScroll = new JScrollPane(sectionList);
		listScroll.setPreferredSize(new Dimension(200, 0));

		cardLayout = new CardLayout();
		cardPanel = new JPanel(cardLayout);

		pluginsPanel = new PluginsPanel();
		addSection("plugins", "Plugins", pluginsPanel);
		addSection("appearance", "Aparência", new AppearancePanel());
		systemPanel = new SystemPanel();
		addSection("system", "Sistema", systemPanel);

		for (SettingsContributor contributor : settingsService.getContributors()) {
			addSection("contrib-" + contributor.id(), contributor.title(), contributor.createPanel());
		}

		sectionList.addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting()) {
				String title = sectionList.getSelectedValue();
				String key = titleToCardKey.get(title);
				if (key != null) {
					cardLayout.show(cardPanel, key);
				}
			}
		});

		sectionList.setSelectedIndex(0);

		panel.add(listScroll, BorderLayout.WEST);
		panel.add(cardPanel, BorderLayout.CENTER);
	}

	private void addSection(String key, String title, JPanel content) {
		sectionModel.addElement(title);
		titleToCardKey.put(title, key);
		cardPanel.add(content, key);
	}

	@OnInit
	public void onInit(ControllerRoot contextApp) {
		getPanel();
		attachUpdateListener();
		syncCatalogUrlField();
		if (pluginsPanel != null) {
			pluginsPanel.refresh();
		}
		requestCatalogCheck();
	}

	private void requestCatalogCheck() {
		if (pluginUpdateService == null) {
			return;
		}
		try {
			pluginUpdateService.checkForUpdates(false);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível solicitar a atualização do catálogo de plugins", ex);
		}
	}

	@OnChange
	public void onChage(ControllerRoot contextApp) {
		getPanel();
		attachUpdateListener();
		syncCatalogUrlField();
		if (pluginsPanel != null) {
			pluginsPanel.refresh();
		}
		if (systemPanel != null) {
			systemPanel.start();
		}
	}

	@OnHide
	public void onHide() {
		detachUpdateListener();
		if (systemPanel != null) {
			systemPanel.stop();
		}
	}

	@OnDispose
	public void onDispose() {
		onHide();
	}

	private void attachUpdateListener() {
		if (pluginUpdateService == null || updateListenerRegistered) {
			return;
		}
		try {
			pluginUpdateService.addListener(updateStatusListener);
			updateListenerRegistered = true;
		} catch (RuntimeException ex) {
			log.warn("Não foi possível registrar o listener de atualizações de plugins", ex);
		}
	}

	private void detachUpdateListener() {
		if (pluginUpdateService == null || !updateListenerRegistered) {
			return;
		}
		try {
			pluginUpdateService.removeListener(updateStatusListener);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível remover o listener de atualizações de plugins", ex);
		} finally {
			updateListenerRegistered = false;
		}
	}

	boolean isUpdateListenerRegistered() {
		return updateListenerRegistered;
	}

	private void reloadMenus() {
		root.fireEvent(new LoadMenuRequested());
	}

	private JFrame parentFrame() {
		return root == null ? null : root.getFrame();
	}

	private void syncCatalogUrlField() {
		if (catalogUrlField != null && pluginUpdateService != null) {
			catalogUrlField.setText(currentCatalogUrl());
		}
	}

	private String currentCatalogUrl() {
		if (pluginUpdateService == null) {
			return "";
		}
		try {
			String url = pluginUpdateService.getCatalogUrl();
			return url == null ? "" : url;
		} catch (RuntimeException ex) {
			log.warn("Não foi possível ler a URL do catálogo", ex);
			return "";
		}
	}

	private boolean anyOperationInProgress() {
		return checkingUpdates.get() || updatingPluginId.get() != null || installingPluginId.get() != null
				|| rollbackingPluginId.get() != null;
	}

	private void applyProgress(JProgressBar progressBar, DownloadProgress progress) {
		if (progress == null) {
			return;
		}
		double percent = progress.percent();
		if (Double.isNaN(percent) || percent < 0) {
			percent = 0;
		}
		if (percent > 100) {
			percent = 100;
		}
		int value = (int) Math.round(percent);
		progressBar.setIndeterminate(false);
		progressBar.setValue(value);
		progressBar.setString(value + "%");
	}

	private PluginUpdateStatus readStatus(String pluginId) {
		if (pluginUpdateService == null || pluginId == null) {
			return null;
		}
		try {
			return pluginUpdateService.statusOf(pluginId);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível ler o status de atualização do plugin {}", pluginId, ex);
			return null;
		}
	}

	private void notifyInfo(String message) {
		if (root != null) {
			root.addNotification(message, TaskNotificationType.INFO);
		}
	}

	private void notifySuccess(String message) {
		if (root != null) {
			root.addNotification(message, TaskNotificationType.SUCCESS);
		}
	}

	private void notifyWarning(String message) {
		if (root != null) {
			root.addNotification(message, TaskNotificationType.WARN);
		}
	}

	private void notifyAvailableUpdate(PluginUpdateStatus status) {
		if (status == null || !status.updateAvailable()) {
			return;
		}
		String pluginId = status.pluginId();
		String latestVersion = status.latestVersion();
		if (pluginId == null || pluginId.isBlank() || latestVersion == null || latestVersion.isBlank()) {
			return;
		}
		String version = latestVersion.trim();
		try {
			if (!notificationTracker.shouldNotify(pluginId, version)) {
				return;
			}
		} catch (RuntimeException ex) {
			log.warn("Não foi possível verificar a notificação da versão {} do plugin {}", version, pluginId, ex);
			return;
		}
		notificationTracker.markNotified(pluginId, version);
		notifyInfo("Nova versão " + version + " do plugin " + pluginId + " disponível");
	}

	private void notifyError(String message) {
		if (root != null) {
			root.addNotification(message, TaskNotificationType.ERROR);
		}
	}

	private void showErrorDialog(String title, String message) {
		JOptionPane.showMessageDialog(parentFrame(), message, title, JOptionPane.ERROR_MESSAGE);
	}

	private static Throwable unwrap(Throwable error) {
		Throwable current = error;
		while ((current instanceof CompletionException || current instanceof ExecutionException)
				&& current.getCause() != null && current.getCause() != current) {
			current = current.getCause();
		}
		return current;
	}

	private static String formatErrorMessage(Throwable error) {
		Throwable cause = unwrap(error);
		if (cause == null) {
			return "Erro desconhecido";
		}
		String message = cause.getMessage();
		if (cause instanceof PluginUpdateException updateException) {
			String code = updateException.getErrorCode() == null ? null : updateException.getErrorCode().name();
			if (message == null || message.isBlank()) {
				message = code == null ? "Erro ao atualizar plugin" : code;
			} else if (code != null && !message.contains(code)) {
				message = message + " (" + code + ")";
			}
			return message;
		}
		if (message == null || message.isBlank()) {
			return cause.toString();
		}
		return message;
	}

	// ======================================================================
	// Painel de plugins
	// ======================================================================
	private class PluginsPanel extends JPanel {

		private static final long serialVersionUID = 1L;
		private final JPanel listPanel;

		PluginsPanel() {
			setLayout(new BorderLayout());

			JButton installButton = new JButton("Instalar plugin...");
			installButton.addActionListener(e -> installPlugin());
			JButton refreshButton = new JButton("Atualizar");
			refreshButton.addActionListener(e -> refresh());

			JPanel top;
			if (pluginUpdateService == null) {
				top = new JPanel(new FlowLayout(FlowLayout.RIGHT));
				top.add(installButton);
				top.add(refreshButton);
			} else {
				top = new JPanel(new BorderLayout(0, 4));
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
				actions.add(installButton);
				actions.add(refreshButton);
				top.add(actions, BorderLayout.SOUTH);
			}
			add(top, BorderLayout.NORTH);

			listPanel = new JPanel();
			listPanel.setLayout(new javax.swing.BoxLayout(listPanel, javax.swing.BoxLayout.Y_AXIS));
			add(new JScrollPane(listPanel), BorderLayout.CENTER);
		}

		private void installPlugin() {
			JFileChooser chooser = new JFileChooser();
			chooser.setDialogTitle("Selecione um plugin (.jar)");
			chooser.setFileFilter(new FileNameExtensionFilter("Arquivos JAR (*.jar)", "jar"));
			if (chooser.showOpenDialog(root.getFrame()) == JFileChooser.APPROVE_OPTION) {
				File selected = chooser.getSelectedFile();
				try {
					osgiService.copyInstallBundle(selected.getCanonicalPath());
					root.addNotification("Plugin copiado. A instalação ocorrerá automaticamente.",
							com.dsg.nexusmod.ui.TaskNotificationType.INFO);
				} catch (Exception e2) {
					log.error("Erro ao instalar o plugin selecionado", e2);
					JOptionPane.showMessageDialog(root.getFrame(), "Erro ao instalar o plugin: " + e2.getMessage(),
							"Erro", JOptionPane.ERROR_MESSAGE);
				}
			}
		}

		private void saveCatalogUrl(String url) {
			if (pluginUpdateService == null) {
				return;
			}
			SwingWorker<Void, Void> worker = new SwingWorker<>() {
				@Override
				protected Void doInBackground() {
					pluginUpdateService.setCatalogUrl(url);
					return null;
				}

				@Override
				protected void done() {
					try {
						get();
					} catch (InterruptedException ex) {
						Thread.currentThread().interrupt();
						syncCatalogUrlField();
						notifyError("Salvamento da URL do catálogo interrompido.");
						return;
					} catch (ExecutionException ex) {
						syncCatalogUrlField();
						Throwable cause = unwrap(ex);
						if (cause instanceof IllegalArgumentException) {
							String message = cause.getMessage();
							showErrorDialog("URL do catálogo inválida",
									message == null || message.isBlank() ? "Informe uma URL HTTPS válida." : message);
						} else {
							showErrorDialog("Erro ao salvar URL do catálogo", formatErrorMessage(cause));
						}
						return;
					}
					syncCatalogUrlField();
					notifySuccess("URL do catálogo salva. Verificando atualizações...");
					refresh();
				}
			};
			worker.execute();
		}

		private void restoreDefaultCatalogUrl() {
			if (pluginUpdateService == null) {
				return;
			}
			String defaultUrl;
			try {
				defaultUrl = pluginUpdateService.defaultCatalogUrl();
			} catch (RuntimeException ex) {
				showErrorDialog("Erro ao restaurar URL padrão", formatErrorMessage(ex));
				return;
			}
			saveCatalogUrl(defaultUrl);
		}

		private void checkForUpdates() {
			if (pluginUpdateService == null || !checkingUpdates.compareAndSet(false, true)) {
				return;
			}
			setCheckButtonState(true);
			refresh();
			CompletableFuture<Void> future;
			try {
				future = pluginUpdateService.checkForUpdates(true);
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
			checkingUpdates.set(false);
			setCheckButtonState(false);
			if (error != null) {
				String message = formatErrorMessage(error);
				showErrorDialog("Erro ao verificar atualizações", message);
				notifyError("Erro ao verificar atualizações: " + message);
			} else {
				int count = countAvailableUpdates();
				if (count == 0) {
					notifyInfo("Nenhuma atualização encontrada.");
				} else {
					notifyInfo("Verificação concluída: " + count + " atualização(ões) encontrada(s).");
				}
			}
			refresh();
		}

		private void setCheckButtonState(boolean checking) {
			if (checkUpdatesButton == null) {
				return;
			}
			checkUpdatesButton.setEnabled(!checking);
			checkUpdatesButton.setText(checking ? "Verificando..." : "Verificar atualizações");
		}

		private int countAvailableUpdates() {
			if (pluginUpdateService == null) {
				return 0;
			}
			try {
				Map<String, PluginUpdateStatus> statuses = pluginUpdateService.statuses();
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

		void refresh() {
			listPanel.removeAll();
			Set<String> installedIds = new HashSet<>();
			List<Plugin> plugins = osgiService.availablePlugins();
			if (plugins != null) {
				for (Plugin plugin : plugins) {
					if (plugin.getPluginId() != null) {
						installedIds.add(plugin.getPluginId());
					}
					listPanel.add(new PluginRow(plugin));
				}
			}
			if (pluginUpdateService != null) {
				List<PluginUpdateStatus> catalogItems = new ArrayList<>();
				try {
					Map<String, PluginUpdateStatus> statuses = pluginUpdateService.statuses();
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
			this.status = readStatus(plugin.getPluginId());
			String pluginId = plugin.getPluginId();
			boolean updating = pluginId != null && pluginId.equals(updatingPluginId.get());
			boolean rollbacking = pluginId != null && pluginId.equals(rollbackingPluginId.get());
			boolean anyOperation = anyOperationInProgress();
			this.model = new PluginUpdateUiModel(status, checkingUpdates.get(), updating, rollbacking, anyOperation);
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
			if (pluginUpdateService != null && model.hasRollbackCandidates()) {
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
			if (pluginUpdateService != null) {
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
				showErrorDialog("Não foi possível abrir a página do plugin",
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
			if (pluginUpdateService == null || !model.canRollback()) {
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
			int confirm = JOptionPane.showConfirmDialog(parentFrame(),
					"Voltar o plugin '" + pluginId + "' da versão " + originVersion
							+ " para a versão " + targetVersion + "?\n"
							+ "O plugin será recarregado e o estado ativo/desativado será preservado.",
					"Voltar plugin", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
			if (confirm != JOptionPane.YES_OPTION) {
				return;
			}
			if (updatingPluginId.get() != null || !rollbackingPluginId.compareAndSet(null, pluginId)) {
				notifyWarning("Já existe uma operação em andamento.");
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
				future = pluginUpdateService.rollback(pluginId, targetVersion);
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
			JDialog dialog = new JDialog(parentFrame(), "Voltando plugin", true);
			dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
			JPanel content = new JPanel(new BorderLayout(0, 10));
			content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
			content.add(new JLabel("Restaurando o plugin '" + pluginId + "' para a versão "
					+ targetVersion + "..."), BorderLayout.NORTH);
			content.add(progressBar, BorderLayout.CENTER);
			dialog.setContentPane(content);
			dialog.setSize(380, 120);
			dialog.setLocationRelativeTo(parentFrame());
			return dialog;
		}

		private void finishRollback(String pluginId, JDialog dialog, String targetVersion, Throwable error) {
			if (dialog != null) {
				dialog.dispose();
			}
			rollbackingPluginId.compareAndSet(pluginId, null);
			if (error != null) {
				String message = formatErrorMessage(error);
				showErrorDialog("Erro ao voltar plugin",
						"Falha ao voltar o plugin '" + pluginId + "' para a versão " + targetVersion
								+ ": " + message + "\nA versão atual foi mantida.");
				notifyError("Erro ao voltar o plugin '" + pluginId + "' para " + targetVersion + ": " + message);
			} else {
				String restoredVersion = resolveInstalledVersion(pluginId, targetVersion);
				notifySuccess("Plugin restaurado para " + restoredVersion + ".");
			}
			pluginsPanel.refresh();
		}

		private void updatePlugin() {
			if (pluginUpdateService == null || !model.isUpdateButtonEnabled()) {
				return;
			}
			String pluginId = plugin.getPluginId();
			int confirm = JOptionPane.showConfirmDialog(parentFrame(),
					"Atualizar o plugin '" + pluginId + "' para a versão " + model.latestVersionText() + "?\n"
							+ "O plugin será parado, atualizado e recarregado.",
					"Atualizar plugin", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
			if (confirm != JOptionPane.YES_OPTION) {
				return;
			}
			if (!updatingPluginId.compareAndSet(null, pluginId)) {
				notifyWarning("Já existe uma atualização em andamento.");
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
				future = pluginUpdateService.update(pluginId, progress -> {
					try {
						SwingUtilities.invokeLater(() -> applyProgress(progressBar, progress));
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
			JDialog dialog = new JDialog(parentFrame(), "Atualizando plugin", true);
			dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
			JPanel content = new JPanel(new BorderLayout(0, 10));
			content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
			content.add(new JLabel("Atualizando o plugin '" + pluginId + "'..."), BorderLayout.NORTH);
			content.add(progressBar, BorderLayout.CENTER);
			dialog.setContentPane(content);
			dialog.setSize(360, 120);
			dialog.setLocationRelativeTo(parentFrame());
			return dialog;
		}

		private void finishUpdate(String pluginId, JDialog dialog, String targetVersion, Throwable error) {
			if (dialog != null) {
				dialog.dispose();
			}
			updatingPluginId.compareAndSet(pluginId, null);
			if (error != null) {
				String message = formatErrorMessage(error);
				showErrorDialog("Erro ao atualizar o plugin",
						"Falha ao atualizar o plugin '" + pluginId + "': " + message
								+ "\nA versão anterior foi mantida.");
				notifyError("Erro ao atualizar o plugin '" + pluginId + "': " + message);
			} else {
				String newVersion = resolveInstalledVersion(pluginId, targetVersion);
				notifySuccess("Plugin '" + pluginId + "' atualizado para " + newVersion + ".");
			}
			pluginsPanel.refresh();
		}

		private String resolveInstalledVersion(String pluginId, String fallback) {
			PluginUpdateStatus current = readStatus(pluginId);
			if (current != null && current.installedVersion() != null && !current.installedVersion().isBlank()) {
				return current.installedVersion();
			}
			return fallback == null || fallback.isBlank() || "—".equals(fallback) ? "versão atual" : fallback;
		}

		private boolean isActive() {
			return plugin.state() == PluginState.STARTED;
		}

		private void toggle() {
			String id = plugin.getPluginId();
			if (isActive()) {
				osgiService.disablePlugin(id);
				root.removeMenuByPlugin(id);
			} else {
				osgiService.enablePlugin(id);
			}
			reloadMenus();
			pluginsPanel.refresh();
		}

		private void delete() {
			String id = plugin.getPluginId();
			int confirm = JOptionPane.showConfirmDialog(root.getFrame(),
					"Remover o plugin '" + id + "' do disco?", "Remover plugin", JOptionPane.YES_NO_OPTION);
			if (confirm == JOptionPane.YES_OPTION) {
				osgiService.deleteBundle(id);
				root.removeMenuByPlugin(id);
				reloadMenus();
				pluginsPanel.refresh();
			}
		}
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
			installButton.setEnabled(!anyOperationInProgress());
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
			if (pluginUpdateService == null) {
				return;
			}
			String pluginId = release.pluginId();
			String version = release.version();
			int confirm = JOptionPane.showConfirmDialog(parentFrame(),
					"Instalar o plugin '" + pluginId + "' na versão " + version + "?",
					"Instalar plugin", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
			if (confirm != JOptionPane.YES_OPTION) {
				return;
			}
			if (!installingPluginId.compareAndSet(null, pluginId)) {
				notifyWarning("Já existe uma operação em andamento.");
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
				future = pluginUpdateService.install(pluginId, progress -> {
					try {
						SwingUtilities.invokeLater(() -> applyProgress(progressBar, progress));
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
			JDialog dialog = new JDialog(parentFrame(), "Instalando plugin", true);
			dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
			JPanel content = new JPanel(new BorderLayout(0, 10));
			content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
			content.add(new JLabel("Instalando o plugin '" + pluginId + "' na versão " + version + "..."),
					BorderLayout.NORTH);
			content.add(progressBar, BorderLayout.CENTER);
			dialog.setContentPane(content);
			dialog.setSize(380, 120);
			dialog.setLocationRelativeTo(parentFrame());
			return dialog;
		}

		private void finishInstall(String pluginId, String targetVersion, JDialog dialog, Throwable error) {
			if (dialog != null) {
				dialog.dispose();
			}
			installingPluginId.compareAndSet(pluginId, null);
			if (error != null) {
				String message = formatErrorMessage(error);
				showErrorDialog("Erro ao instalar plugin",
						"Falha ao instalar o plugin '" + pluginId + "': " + message);
				notifyError("Erro ao instalar o plugin '" + pluginId + "': " + message);
			} else {
				notifySuccess("Plugin '" + pluginId + "' instalado na versão " + targetVersion + ".");
			}
			pluginsPanel.refresh();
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
				showErrorDialog("Não foi possível abrir a página do plugin",
						ex.getMessage() == null ? "Erro desconhecido" : ex.getMessage());
			}
		}
	}

	// ======================================================================
	// Painel de aparência (temas)
	// ======================================================================
	private class AppearancePanel extends JPanel {

		private static final long serialVersionUID = 1L;

		AppearancePanel() {
			AppearanceSettings appearance = new AppearanceSettings(settingsService);

			setLayout(new GridBagLayout());
			GridBagConstraints gbc = new GridBagConstraints();
			gbc.insets = new Insets(6, 6, 6, 6);
			gbc.anchor = GridBagConstraints.WEST;

			gbc.gridx = 0;
			gbc.gridy = 0;
			add(new JLabel("Tema:"), gbc);

			JComboBox<String> themeCombo = new JComboBox<>();
			for (ThemeManager.Theme theme : themeManager.getThemes()) {
				themeCombo.addItem(theme.name());
			}
			themeCombo.setSelectedItem(currentThemeName());
			themeCombo.addActionListener(e -> {
				int idx = themeCombo.getSelectedIndex();
				if (idx >= 0 && idx < themeManager.getThemes().size()) {
					themeManager.apply(themeManager.getThemes().get(idx).id());
				}
			});

			gbc.gridx = 1;
			gbc.gridy = 0;
			add(themeCombo, gbc);

			gbc.gridx = 0;
			gbc.gridy = 1;
			add(new JLabel("Texto do cabeçalho:"), gbc);

			JPanel headerRow = new JPanel(new BorderLayout(6, 0));
			JTextField headerField = new JTextField(appearance.headerText(), 24);
			JButton saveHeaderButton = new JButton("Salvar");
			Runnable saveHeader = () -> {
				appearance.saveHeaderText(headerField.getText());
				String applied = appearance.headerText();
				headerField.setText(applied);
				if (root != null) {
					root.getPanel().setHeaderText(applied);
				}
			};
			saveHeaderButton.addActionListener(e -> saveHeader.run());
			headerField.addActionListener(e -> saveHeader.run());
			headerRow.add(headerField, BorderLayout.CENTER);
			headerRow.add(saveHeaderButton, BorderLayout.EAST);

			gbc.gridx = 1;
			gbc.gridy = 1;
			gbc.weightx = 1.0;
			gbc.fill = GridBagConstraints.HORIZONTAL;
			add(headerRow, gbc);

			gbc.gridx = 0;
			gbc.gridy = 2;
			gbc.weightx = 0;
			gbc.fill = GridBagConstraints.NONE;
			add(new JLabel("Largura do menu lateral:"), gbc);

			JPanel widthRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
			JComboBox<AppearanceSettings.MenuWidthMode> widthModeCombo = new JComboBox<>();
			for (AppearanceSettings.MenuWidthMode mode : AppearanceSettings.MenuWidthMode.values()) {
				widthModeCombo.addItem(mode);
			}
			widthModeCombo.setSelectedItem(appearance.menuWidthMode());

			JSpinner widthSpinner = new JSpinner(new SpinnerNumberModel(appearance.menuWidth(),
					AppearanceSettings.MIN_MENU_WIDTH, AppearanceSettings.MAX_MENU_WIDTH, 10));
			widthSpinner.setEnabled(appearance.menuWidthMode() == AppearanceSettings.MenuWidthMode.FIXED);

			Runnable applyMenuWidth = () -> {
				Object selected = widthModeCombo.getSelectedItem();
				AppearanceSettings.MenuWidthMode mode = selected instanceof AppearanceSettings.MenuWidthMode m
						? m
						: AppearanceSettings.DEFAULT_MENU_WIDTH_MODE;
				int width = ((Number) widthSpinner.getValue()).intValue();
				appearance.saveMenuWidthMode(mode);
				appearance.saveMenuWidth(width);
				boolean auto = mode == AppearanceSettings.MenuWidthMode.AUTO;
				widthSpinner.setEnabled(!auto);
				if (root != null) {
					root.getPanel().configureSideMenuWidth(auto, width);
				}
			};
			widthModeCombo.addActionListener(e -> applyMenuWidth.run());
			widthSpinner.addChangeListener(e -> applyMenuWidth.run());

			widthRow.add(widthModeCombo);
			widthRow.add(widthSpinner);
			widthRow.add(new JLabel("px"));

			gbc.gridx = 1;
			gbc.gridy = 2;
			add(widthRow, gbc);

			gbc.gridx = 0;
			gbc.gridy = 3;
			gbc.weightx = 0;
			gbc.fill = GridBagConstraints.NONE;
			add(new JLabel("Menu lateral na inicialização:"), gbc);

			JComboBox<AppearanceSettings.MenuStartupMode> menuCombo = new JComboBox<>();
			for (AppearanceSettings.MenuStartupMode mode : AppearanceSettings.MenuStartupMode.values()) {
				menuCombo.addItem(mode);
			}
			menuCombo.setSelectedItem(appearance.menuStartupMode());
			menuCombo.addActionListener(e -> {
				Object selected = menuCombo.getSelectedItem();
				if (selected instanceof AppearanceSettings.MenuStartupMode mode) {
					appearance.saveMenuStartupMode(mode);
				}
			});

			gbc.gridx = 1;
			gbc.gridy = 3;
			add(menuCombo, gbc);

			gbc.gridx = 0;
			gbc.gridy = 4;
			gbc.weightx = 0;
			gbc.fill = GridBagConstraints.NONE;
			add(new JLabel("Janela na inicialização:"), gbc);

			JComboBox<AppearanceSettings.WindowStartupMode> windowCombo = new JComboBox<>();
			for (AppearanceSettings.WindowStartupMode mode : AppearanceSettings.WindowStartupMode.values()) {
				windowCombo.addItem(mode);
			}
			windowCombo.setSelectedItem(appearance.windowStartupMode());
			windowCombo.addActionListener(e -> {
				Object selected = windowCombo.getSelectedItem();
				if (selected instanceof AppearanceSettings.WindowStartupMode mode) {
					appearance.saveWindowStartupMode(mode);
				}
			});

			gbc.gridx = 1;
			gbc.gridy = 4;
			add(windowCombo, gbc);

			gbc.gridx = 0;
			gbc.gridy = 5;
			gbc.gridwidth = 2;
			gbc.weightx = 1.0;
			gbc.fill = GridBagConstraints.HORIZONTAL;
			JLabel hint = new JLabel(
					"Tema, texto do cabeçalho e largura do menu são aplicados imediatamente; as opções de abertura do menu e da janela são usadas na próxima execução.");
			hint.setFont(new Font("Arial", Font.ITALIC, 12));
			add(hint, gbc);
		}

		private String currentThemeName() {
			String current = themeManager.getCurrentThemeId();
			return themeManager.getThemes().stream().filter(t -> t.id().equals(current)).map(ThemeManager.Theme::name)
					.findFirst().orElse(themeManager.getThemes().get(0).name());
		}
	}

	// ======================================================================
	// Painel de observabilidade do sistema
	// ======================================================================
	private class SystemPanel extends JPanel {

		private static final long serialVersionUID = 1L;
		private final JLabel heapLabel = new JLabel();
		private final JLabel nonHeapLabel = new JLabel();
		private final JLabel threadsLabel = new JLabel();
		private final JLabel uptimeLabel = new JLabel();
		private final JLabel cpusLabel = new JLabel();
		private final JLabel pluginsLabel = new JLabel();
		private Timer timer;

		SystemPanel() {
			setLayout(new GridBagLayout());
			GridBagConstraints gbc = new GridBagConstraints();
			gbc.insets = new Insets(6, 6, 6, 6);
			gbc.anchor = GridBagConstraints.WEST;
			gbc.fill = GridBagConstraints.HORIZONTAL;

			addRow(gbc, 0, "Memória heap:", heapLabel);
			addRow(gbc, 1, "Memória não-heap:", nonHeapLabel);
			addRow(gbc, 2, "Threads ativas:", threadsLabel);
			addRow(gbc, 3, "Uptime:", uptimeLabel);
			addRow(gbc, 4, "Processadores:", cpusLabel);
			addRow(gbc, 5, "Plugins carregados:", pluginsLabel);
		}

		private void addRow(GridBagConstraints gbc, int row, String label, JLabel value) {
			gbc.gridx = 0;
			gbc.gridy = row;
			gbc.weightx = 0;
			gbc.fill = GridBagConstraints.NONE;
			add(new JLabel(label), gbc);

			gbc.gridx = 1;
			gbc.gridy = row;
			gbc.weightx = 1.0;
			gbc.fill = GridBagConstraints.HORIZONTAL;
			add(value, gbc);
		}

		void start() {
			if (timer != null) {
				return;
			}
			refresh();
			timer = new Timer(2000, e -> refresh());
			timer.start();
		}

		void stop() {
			if (timer != null) {
				timer.stop();
				timer = null;
			}
		}

		private void refresh() {
			MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
			RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();

			long heapUsed = memory.getHeapMemoryUsage().getUsed();
			long heapMax = memory.getHeapMemoryUsage().getMax();
			long nonHeapUsed = memory.getNonHeapMemoryUsage().getUsed();
			long nonHeapMax = memory.getNonHeapMemoryUsage().getMax();

			heapLabel.setText(String.format("%s / %s (máx %s)", mb(heapUsed), mb(heapMax == -1 ? heapUsed : heapMax),
					heapMax == -1 ? "indefinido" : mb(heapMax)));
			nonHeapLabel.setText(String.format("%s / %s", mb(nonHeapUsed), nonHeapMax == -1 ? "indefinido" : mb(nonHeapMax)));
			threadsLabel.setText(String.valueOf(Thread.activeCount()));
			uptimeLabel.setText(formatUptime(runtime.getUptime()));
			cpusLabel.setText(String.valueOf(Runtime.getRuntime().availableProcessors()));
			pluginsLabel.setText(String.valueOf(osgiService.bundles().size()));
		}

		private String mb(long bytes) {
			return String.format("%.1f MB", bytes / 1024.0 / 1024.0);
		}

		private String formatUptime(long millis) {
			long totalSeconds = millis / 1000;
			long days = totalSeconds / 86400;
			long hours = (totalSeconds % 86400) / 3600;
			long minutes = (totalSeconds % 3600) / 60;
			long seconds = totalSeconds % 60;
			return String.format("%dd %02d:%02d:%02d", days, hours, minutes, seconds);
		}
	}
}
