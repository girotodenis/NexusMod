package com.dsg.ui.settings;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;

import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.ui.AppController;
import com.dsg.ui.theme.ThemeManager;

/**
 * Seção de aparência: tema, cabeçalho e menu lateral.
 */
public class AppearanceSettingsSection extends JPanel {

	private static final long serialVersionUID = 1L;

	private final AppController root;
	private final SettingsService settingsService;
	private final ThemeManager themeManager;

	public AppearanceSettingsSection(AppController root, SettingsService settingsService,
			ThemeManager themeManager) {
		this.root = root;
		this.settingsService = settingsService;
		this.themeManager = themeManager;
		build();
	}

	private void build() {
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
