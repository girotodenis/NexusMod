package com.dsg.ui.settings;

import java.awt.BorderLayout;
import java.awt.CardLayout;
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
import java.util.LinkedHashMap;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JToggleButton;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.filechooser.FileNameExtensionFilter;

import org.pf4j.PluginState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.ui.OnChange;
import com.dsg.nexusmod.ui.OnDispose;
import com.dsg.nexusmod.ui.OnHide;
import com.dsg.nexusmod.ui.OnInit;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.ui.AppController;
import com.dsg.ui.theme.ThemeManager;

/**
 * Tela de configurações globais do sistema. Consolida: gerenciamento de
 * plugins (instalar, ativar/desativar, remover), temas, observabilidade do
 * sistema e seções de configuração contribuídas por plugins.
 */
public class GlobalSettingsController implements ControllerContent<JPanel>, OnInit, OnChange, OnHide, OnDispose {

	private static final Logger log = LoggerFactory.getLogger(GlobalSettingsController.class);

	private final AppController root;
	private final OSGiFramework osgiService;
	private final SettingsService settingsService;
	private final ThemeManager themeManager;
	private final PluginUpdateService pluginUpdateService;

	private JPanel panel;
	private CardLayout cardLayout;
	private JPanel cardPanel;
	private DefaultListModel<String> sectionModel;
	private JList<String> sectionList;
	private final Map<String, String> titleToCardKey = new LinkedHashMap<>();

	private PluginsPanel pluginsPanel;
	private SystemPanel systemPanel;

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

	@Override
	public void onInit(ControllerRoot contextApp) {
		getPanel();
		if (pluginsPanel != null) {
			pluginsPanel.refresh();
		}
	}

	@Override
	public void onChage(ControllerRoot contextApp) {
		getPanel();
		if (systemPanel != null) {
			systemPanel.start();
		}
	}

	@Override
	public void onHide() {
		if (systemPanel != null) {
			systemPanel.stop();
		}
	}

	@Override
	public void onDispose() {
		onHide();
	}

	private void reloadMenus() {
		root.fireEvent("app.loadMenu", true);
	}

	// ======================================================================
	// Painel de plugins
	// ======================================================================
	private class PluginsPanel extends JPanel {

		private static final long serialVersionUID = 1L;
		private final JPanel listPanel;

		PluginsPanel() {
			setLayout(new BorderLayout());

			JPanel top = new JPanel(new FlowLayout(FlowLayout.RIGHT));
			JButton installButton = new JButton("Instalar plugin...");
			installButton.addActionListener(e -> installPlugin());
			JButton refreshButton = new JButton("Atualizar");
			refreshButton.addActionListener(e -> refresh());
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

		void refresh() {
			listPanel.removeAll();
			for (Plugin plugin : osgiService.availablePlugins()) {
				listPanel.add(new PluginRow(plugin));
			}
			listPanel.revalidate();
			listPanel.repaint();
		}
	}

	private class PluginRow extends JPanel {

		private static final long serialVersionUID = 1L;
		private final Plugin plugin;
		private final JToggleButton toggleButton;

		PluginRow(Plugin plugin) {
			this.plugin = plugin;
			setLayout(new GridBagLayout());
			setBorder(BorderFactory.createTitledBorder(plugin.getPluginId()));
			setMaximumSize(new Dimension(Integer.MAX_VALUE, 110));
			setAlignmentX(LEFT_ALIGNMENT);

			GridBagConstraints gbc = new GridBagConstraints();
			gbc.insets = new Insets(4, 6, 4, 6);

			gbc.gridx = 0;
			gbc.gridy = 0;
			gbc.weightx = 1.0;
			gbc.anchor = GridBagConstraints.WEST;
			gbc.fill = GridBagConstraints.HORIZONTAL;
			add(new JLabel(String.format("Versão %s | Estado: %s", plugin.getVersao(), plugin.getState())), gbc);

			gbc.gridx = 1;
			gbc.gridy = 0;
			gbc.weightx = 0;
			gbc.anchor = GridBagConstraints.EAST;
			gbc.fill = GridBagConstraints.NONE;

			JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
			toggleButton = new JToggleButton(isActive() ? "Desativar" : "Ativar", isActive());
			toggleButton.addActionListener(e -> toggle());
			JButton deleteButton = new JButton("Remover");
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
		}

		private boolean isActive() {
			return PluginState.STARTED.name().equals(plugin.getState());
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

	// ======================================================================
	// Painel de aparência (temas)
	// ======================================================================
	private class AppearancePanel extends JPanel {

		private static final long serialVersionUID = 1L;

		AppearancePanel() {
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
			gbc.gridwidth = 2;
			gbc.weightx = 1.0;
			gbc.fill = GridBagConstraints.HORIZONTAL;
			JLabel hint = new JLabel("O tema selecionado é salvo e reaplicado na próxima execução.");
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
