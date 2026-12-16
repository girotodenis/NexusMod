package com.dsg.ui.settings;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.application.PluginManagementUseCase;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.lifecycle.OnChange;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnHide;
import com.dsg.nexusmod.ui.lifecycle.OnInit;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.ui.AppController;
import com.dsg.ui.theme.ThemeManager;

/**
 * Tela de configurações globais. Compõe as seções independentes de plugins,
 * catálogo, aparência, sistema e contribuições dos plugins.
 */
public class GlobalSettingsController implements ControllerContent<JPanel> {

	private final AppController root;
	private final PluginManagementUseCase osgiService;
	private final SettingsService settingsService;
	private final ThemeManager themeManager;
	private final PluginUpdateSection updateSection;

	private JPanel panel;
	private CardLayout cardLayout;
	private JPanel cardPanel;
	private DefaultListModel<String> sectionModel;
	private JList<String> sectionList;
	private final Map<String, String> titleToCardKey = new LinkedHashMap<>();

	private PluginsSettingsSection pluginsSection;
	private CatalogSettingsSection catalogSection;
	private AppearanceSettingsSection appearanceSection;
	private SystemMetricsSection systemSection;

	public GlobalSettingsController(AppController root, PluginManagementUseCase osgiService, SettingsService settingsService,
			ThemeManager themeManager) {
		this(root, osgiService, settingsService, themeManager, null);
	}

	public GlobalSettingsController(AppController root, PluginManagementUseCase osgiService, SettingsService settingsService,
			ThemeManager themeManager, PluginUpdateService pluginUpdateService) {
		this.root = root;
		this.osgiService = osgiService;
		this.settingsService = settingsService;
		this.themeManager = themeManager;
		this.updateSection = new PluginUpdateSection(root, osgiService, settingsService, pluginUpdateService);
	}

	public PluginUpdateService getPluginUpdateService() {
		return updateSection.service();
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

		updateSection.setOnStatusChanged(this::refresh);
		JPanel pluginsPage = new JPanel(new BorderLayout(0, 8));
		catalogSection = new CatalogSettingsSection(updateSection, this::refresh);
		pluginsSection = new PluginsSettingsSection(root, updateSection, this::refresh);
		pluginsPage.add(catalogSection, BorderLayout.NORTH);
		pluginsPage.add(pluginsSection, BorderLayout.CENTER);
		addSection("plugins", "Plugins", pluginsPage);

		appearanceSection = new AppearanceSettingsSection(root, settingsService, themeManager);
		addSection("appearance", "Aparência", appearanceSection);

		systemSection = new SystemMetricsSection(osgiService);
		addSection("system", "Sistema", systemSection);

		if (settingsService != null) {
			for (SettingsContributor contributor : settingsService.getContributors()) {
				addSection("contrib-" + contributor.id(), contributor.title(),
						renderContribution(contributor));
			}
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

	private JPanel renderContribution(SettingsContributor contributor) {
		JPanel content = new JPanel(new java.awt.GridBagLayout());
		content.setBorder(javax.swing.BorderFactory.createEmptyBorder(16, 16, 16, 16));
		java.awt.GridBagConstraints gbc = new java.awt.GridBagConstraints();
		gbc.gridx = 0;
		gbc.gridy = 0;
		gbc.anchor = java.awt.GridBagConstraints.WEST;
		gbc.insets = new java.awt.Insets(4, 0, 8, 0);
		int columnLabel = 0;
		int columnControl = 1;
		for (com.dsg.nexusmod.ui.SettingsField field : contributor.fields()) {
			gbc.gridx = columnLabel;
			content.add(new javax.swing.JLabel(field.label() == null ? field.key() : field.label()), gbc);
			gbc.gridx = columnControl;
			String current = settingsService.get(contributor.id(), field.key(), field.defaultValue());
			if (field.type() == com.dsg.nexusmod.ui.SettingsField.Type.BOOLEAN) {
				javax.swing.JCheckBox check = new javax.swing.JCheckBox();
				check.setSelected(Boolean.parseBoolean(current));
				check.addActionListener(e -> settingsService.set(contributor.id(), field.key(),
						String.valueOf(check.isSelected())));
				content.add(check, gbc);
			} else {
				javax.swing.JTextField text = new javax.swing.JTextField(current == null ? "" : current, 24);
				text.addActionListener(e -> settingsService.set(contributor.id(), field.key(), text.getText()));
				text.addFocusListener(new java.awt.event.FocusAdapter() {
					@Override
					public void focusLost(java.awt.event.FocusEvent e) {
						settingsService.set(contributor.id(), field.key(), text.getText());
					}
				});
				content.add(text, gbc);
			}
			gbc.gridy++;
		}
		if (contributor.fields().isEmpty()) {
			content.add(new javax.swing.JLabel("Nenhuma configuração disponível."), gbc);
		}
		return content;
	}

	private void addSection(String key, String title, JPanel content) {
		sectionModel.addElement(title);
		titleToCardKey.put(title, key);
		cardPanel.add(content, key);
	}

	private void refresh() {
		if (pluginsSection != null) {
			pluginsSection.refresh();
		}
		if (catalogSection != null) {
			catalogSection.syncCatalogUrlField();
			catalogSection.refresh();
		}
	}

	@OnInit
	public void onInit(UiHost contextApp) {
		getPanel();
		updateSection.activate();
		refresh();
	}

	@OnChange
	public void onChage(UiHost contextApp) {
		getPanel();
		updateSection.attachUpdateListener();
		refresh();
		if (systemSection != null) {
			systemSection.start();
		}
	}

	@OnHide
	public void onHide() {
		updateSection.deactivate();
		if (systemSection != null) {
			systemSection.stop();
		}
	}

	@OnDispose
	public void onDispose() {
		onHide();
	}

	boolean isUpdateListenerRegistered() {
		return updateSection.isUpdateListenerRegistered();
	}
}
