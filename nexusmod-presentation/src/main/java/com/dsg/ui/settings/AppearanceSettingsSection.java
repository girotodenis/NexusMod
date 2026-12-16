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
 * Painel Swing da seção <b>Aparência</b> das configurações globais.
 *
 * <p>Esta seção é composta por {@link GlobalSettingsController} e exibe controles
 * para tema visual, texto do cabeçalho, largura do menu lateral e modos de
 * abertura do menu e da janela na próxima execução. Os valores são lidos e
 * gravados por meio de {@link AppearanceSettings}, que persiste no namespace
 * {@code system} do {@link SettingsService}.</p>
 *
 * <p>A interação toda (construção dos componentes e listeners) ocorre na EDT do
 * Swing. Tema, texto do cabeçalho e largura do menu são aplicados imediatamente
 * por {@link ThemeManager} e {@link AppController}; os modos de inicialização do
 * menu e da janela apenas persistem a preferência para o próximo carregamento do
 * aplicativo.</p>
 *
 * <p>Os campos {@code root}, {@code settingsService} e {@code themeManager}
 * toleram {@code null} em partes da lógica, evitando erros quando a seção é
 * construída em testes ou sem shell completa.</p>
 */
public class AppearanceSettingsSection extends JPanel {

	/** Identificador de versão para serialização Swing. */
	private static final long serialVersionUID = 1L;

	/** Shell principal usado para aplicar o texto do cabeçalho e a largura do menu. */
	private final AppController root;
	/** Serviço de persistência entregue à fachada {@link AppearanceSettings}. */
	private final SettingsService settingsService;
	/** Gerenciador de temas responsável por listar e aplicar os temas disponíveis. */
	private final ThemeManager themeManager;

	/**
	 * Cria a seção de aparência e monta os componentes na EDT.
	 *
	 * @param root controlador da janela principal; pode ser {@code null} quando
	 *        não há efeitos visuais a aplicar
	 * @param settingsService serviço de configurações no qual as preferências são
	 *        persistidas
	 * @param themeManager gerenciador de temas usado para listar e aplicar o tema
	 *        selecionado
	 */
	public AppearanceSettingsSection(AppController root, SettingsService settingsService,
			ThemeManager themeManager) {
		this.root = root;
		this.settingsService = settingsService;
		this.themeManager = themeManager;
		build();
	}

	/**
	 * Monta o layout em grade da seção e registra os listeners de cada controle.
	 *
	 * <p>As ações dos controles gravam imediatamente as preferências via
	 * {@link AppearanceSettings} e atualizam a shell quando aplicável: mudança de
	 * tema chama {@link ThemeManager#apply(String)}, salvamento do cabeçalho chama
	 * {@code root.getPanel().setHeaderText(String)} e mudança de largura chama
	 * {@code root.getPanel().configureSideMenuWidth(boolean, int)}.</p>
	 */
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
				"Tema, texto do cabeçalho e largura do menu são aplicados imediatamente; as opções de abertura do menu e da janela (incluindo o tamanho no modo \"Lembrar a última vez\") são usadas na próxima execução.");
		hint.setFont(new Font("Arial", Font.ITALIC, 12));
		add(hint, gbc);
	}

	/**
	 * Descobre o nome exibível do tema atualmente aplicado.
	 *
	 * @return nome do tema cujo identificador coincide com o tema atual; quando
	 *         não há correspondência, o nome do primeiro tema disponível
	 */
	private String currentThemeName() {
		String current = themeManager.getCurrentThemeId();
		return themeManager.getThemes().stream().filter(t -> t.id().equals(current)).map(ThemeManager.Theme::name)
				.findFirst().orElse(themeManager.getThemes().get(0).name());
	}
}
