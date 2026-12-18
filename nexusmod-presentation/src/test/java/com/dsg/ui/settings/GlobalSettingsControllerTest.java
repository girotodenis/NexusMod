package com.dsg.ui.settings;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.FlowLayout;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.TitledBorder;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.application.PluginManagementUseCase;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.DownloadProgress;
import com.dsg.nexusmod.updates.PluginRelease;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateStatus;
import com.dsg.ui.theme.ThemeManager;

/**
 * Testes de integração do {@link GlobalSettingsController}.
 * <p>
 * Valida o registro e a remoção de listeners de atualização, a notificação
 * única de novas versões por plugin, a exibição de controles de rollback
 * conforme backups, a listagem de plugins do catálogo com botão de instalação e
 * a seção de aparência com seus campos e combos persistindo nas configurações.
 * Os testes usam serviços falsos ({@link InMemorySettings}, {@link FakeOsgi} e
 * {@link FakeUpdateService}) e executam a manipulação de Swing na EDT.
 */
class GlobalSettingsControllerTest {

	/** URL de catálogo fictícia usada pelo serviço falso de atualizações. */
	private static final String CATALOG_URL = "https://example.github.io/catalog.xml";

	/**
	 * Verifica registro único do listener e sua remoção no ciclo de vida.
	 * <p>
	 * Cenário: controller com serviço de atualizações falso. Ação: chama
	 * {@code onInit}, {@code onChage}, entrega um status ao listener capturado,
	 * chama {@code onHide}, entrega {@code null} ao listener capturado, chama
	 * {@code onChage} e por fim {@code onDispose}. Resultado esperado: o listener
	 * é registrado uma única vez; notificações não lançam exceção; ao esconder, o
	 * listener é removido e a flag {@code isUpdateListenerRegistered()} fica falsa;
	 * reabrir registra novamente e descartar remove.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void listenerEhRegistradoUmaUnicaVezERemovidoAoSair() throws Exception {
		SettingsService settings = new InMemorySettings();
		FakeUpdateService service = new FakeUpdateService();
		GlobalSettingsController controller = new GlobalSettingsController(null, new FakeOsgi(), settings,
				new ThemeManager(null, settings), service);

		controller.onInit(null);
		assertEquals(1, service.listeners.size());
		assertTrue(controller.isUpdateListenerRegistered());

		controller.onChage(null);
		assertEquals(1, service.listeners.size());

		Consumer<PluginUpdateStatus> captured = service.listeners.get(0);
		assertDoesNotThrow(() -> captured.accept(new PluginUpdateStatus("plugin-demo", "1.0.0", "2.0.0", true,
				false, List.of(), null, null, null)));
		SwingUtilities.invokeAndWait(() -> {
		});

		controller.onHide();
		assertTrue(service.listeners.isEmpty());
		assertFalse(controller.isUpdateListenerRegistered());

		assertDoesNotThrow(() -> captured.accept(null));
		SwingUtilities.invokeAndWait(() -> {
		});

		controller.onChage(null);
		assertEquals(1, service.listeners.size());
		controller.onDispose();
		assertTrue(service.listeners.isEmpty());
	}

	/**
	 * Verifica compatibilidade do construtor sem serviço de atualizações.
	 * <p>
	 * Cenário: controller criado com o construtor antigo (sem
	 * {@code PluginUpdateService}). Ação: chama {@code getPanel}, {@code onInit},
	 * {@code onChage}, {@code onHide} e {@code onDispose}. Resultado esperado:
	 * nenhuma exceção é lançada e nenhum listener de atualização é registrado.
	 */
	@Test
	void construtorAntigoComServicoNuloContinuaFuncionando() {
		SettingsService settings = new InMemorySettings();
		GlobalSettingsController controller = new GlobalSettingsController(null, new FakeOsgi(), settings,
				new ThemeManager(null, settings));

		assertDoesNotThrow(() -> {
			controller.getPanel();
			controller.onInit(null);
			controller.onChage(null);
			controller.onHide();
			controller.onDispose();
		});
		assertFalse(controller.isUpdateListenerRegistered());
	}

	/**
	 * Verifica a notificação única por plugin e versão.
	 * <p>
	 * Cenário: controller inicializado com serviço de atualizações falso. Ação:
	 * entrega um status de atualização 2.0.0 duas vezes e depois um status 2.1.0
	 * ao listener registrado. Resultado esperado: a chave
	 * {@code plugins.update.lastNotified.plugin-demo} é gravada com {@code "2.0.0"}
	 * na primeira entrega (uma escrita), não é regravada na repetição e é
	 * atualizada para {@code "2.1.0"} na versão mais nova (duas escritas no total).
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void listenerRegistraNotificacaoUnicaPorPluginVersao() throws Exception {
		InMemorySettings settings = new InMemorySettings();
		FakeUpdateService service = new FakeUpdateService();
		GlobalSettingsController controller = new GlobalSettingsController(null, new FakeOsgi(), settings,
				new ThemeManager(null, settings), service);
		controller.onInit(null);
		Consumer<PluginUpdateStatus> listener = service.listeners.get(0);

		PluginUpdateStatus status = new PluginUpdateStatus("plugin-demo", "1.0.0", "2.0.0", true, false,
				List.of(), null, null, null);
		listener.accept(status);
		SwingUtilities.invokeAndWait(() -> {
		});
		assertEquals("2.0.0", settings.get("system", "plugins.update.lastNotified.plugin-demo", ""));
		assertEquals(1, settings.setCalls);

		listener.accept(status);
		SwingUtilities.invokeAndWait(() -> {
		});
		assertEquals(1, settings.setCalls);

		listener.accept(new PluginUpdateStatus("plugin-demo", "1.0.0", "2.1.0", true, false,
				List.of(), null, null, null));
		SwingUtilities.invokeAndWait(() -> {
		});
		assertEquals("2.1.0", settings.get("system", "plugins.update.lastNotified.plugin-demo", ""));
		assertEquals(2, settings.setCalls);

		controller.onDispose();
	}

	/**
	 * Verifica os controles de rollback exibidos na linha do plugin conforme os
	 * backups.
	 * <p>
	 * Cenário: três montagens do painel de plugins: sem backups, com um único
	 * candidato e com múltiplos candidatos. Ação: inspeciona botões e combos em
	 * cada linha e altera a seleção do combo para 1.0.0. Resultado esperado: sem
	 * backups não há botão nem combo; com um candidato há botão
	 * {@code "Voltar para 1.0.0"} habilitado e nenhum combo; com múltiplos há um
	 * combo com 2.0.0 antes de 1.0.0, botão {@code "Voltar para 2.0.0"}
	 * habilitado e o texto do botão acompanha a seleção.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void linhaExibeControlesDeRollbackConformeBackups() throws Exception {
		Plugin plugin = new Plugin("plugin-demo", "2.0.0", "STARTED", "Demo");

		JPanel semBackup = findPluginRow(buildPluginsPanel(plugin, new PluginUpdateStatus("plugin-demo",
				"2.0.0", "2.0.0", false, false, List.of(), null, null, null)), "plugin-demo");
		assertNotNull(semBackup);
		assertNull(findButton(semBackup, "Voltar para 1.0.0"));
		assertTrue(findComponents(semBackup, JComboBox.class).isEmpty());

		JPanel candidatoUnico = findPluginRow(buildPluginsPanel(plugin, new PluginUpdateStatus("plugin-demo",
				"2.0.0", "2.0.0", false, true, List.of("1.0.0"), null, null, null)), "plugin-demo");
		assertNotNull(candidatoUnico);
		JButton singleButton = findButton(candidatoUnico, "Voltar para 1.0.0");
		assertNotNull(singleButton);
		assertTrue(singleButton.isEnabled());
		assertTrue(findComponents(candidatoUnico, JComboBox.class).isEmpty());

		JPanel multiplos = findPluginRow(buildPluginsPanel(new Plugin("plugin-demo", "3.0.0", "STARTED", "Demo"),
				new PluginUpdateStatus("plugin-demo", "3.0.0", "3.0.0", false, true,
						List.of("1.0.0", "2.0.0"), null, null, null)), "plugin-demo");
		assertNotNull(multiplos);
		List<JComboBox> combos = findComponents(multiplos, JComboBox.class);
		assertEquals(1, combos.size());
		JComboBox<?> combo = combos.get(0);
		assertEquals(2, combo.getItemCount());
		assertEquals("2.0.0", combo.getItemAt(0));
		assertEquals("1.0.0", combo.getItemAt(1));
		JButton multiButton = findButton(multiplos, "Voltar para 2.0.0");
		assertNotNull(multiButton);
		assertTrue(multiButton.isEnabled());

		SwingUtilities.invokeAndWait(() -> combo.setSelectedItem("1.0.0"));
		assertEquals("Voltar para 1.0.0", multiButton.getText());
	}

	/**
	 * Verifica que descrições longas usam quebra de linha, a lista não habilita
	 * rolagem horizontal e os botões de ação ficam alinhados à direita.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void descricaoLongaQuebraLinhaSemScrollHorizontal() throws Exception {
		String description = "Descrição muito longa do plugin para testar quebra ".repeat(20);
		Plugin plugin = new Plugin("plugin-desc", "1.0.0", "STARTED", description);
		JPanel panel = buildPluginsPanel(plugin, new PluginUpdateStatus("plugin-desc", "1.0.0", "1.0.0",
				false, false, List.of(), null, null, null));
		JPanel row = findPluginRow(panel, "plugin-desc");
		assertNotNull(row);

		JLabel descriptionLabel = findComponents(row, JLabel.class).stream()
				.filter(label -> label.getText() != null && label.getText().startsWith("<html>")
						&& label.getText().contains("Descrição muito longa"))
				.findFirst().orElse(null);
		assertNotNull(descriptionLabel);
		assertTrue(descriptionLabel.getText().contains("width:"));

		boolean noHorizontalScroll = findComponents(panel, JScrollPane.class).stream()
				.anyMatch(scroll -> scroll.getHorizontalScrollBarPolicy() == JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		assertTrue(noHorizontalScroll);

		JButton removeButton = findButton(row, "Remover");
		assertNotNull(removeButton);
		assertEquals(FlowLayout.RIGHT, ((FlowLayout) removeButton.getParent().getLayout()).getAlignment());
	}

	/**
	 * Verifica a listagem de plugin disponível apenas no catálogo.
	 * <p>
	 * Cenário: serviço de atualizações retorna um status de plugin ainda não
	 * instalado, com release do catálogo. Ação: inicializa o controller e abre o
	 * painel. Resultado esperado: a linha do plugin contém os botões
	 * {@code "Instalar"} (habilitado), sem botão {@code "Origem"}.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void painelListaPluginsDisponiveisNoCatalogoComBotaoInstalar() throws Exception {
		PluginRelease release = new PluginRelease("plugin-catalogo", "1.2.0", "0.0.1",
				"https://example.github.io/plugin-catalogo/",
				"https://example.github.io/plugin-catalogo/releases/plugin-catalogo-1.2.0.jar",
				"0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", 1024L,
				"Notas", Instant.parse("2026-12-15T12:00:00Z"), "Plugin Catálogo",
				"Plugin para validação e gráficos");
		PluginUpdateStatus catalogOnly = new PluginUpdateStatus("plugin-catalogo", null, "1.2.0", false,
				false, List.of(), release, Instant.parse("2026-12-15T12:00:00Z"), null);
		SettingsService settings = new InMemorySettings();
		FakeUpdateService service = new FakeUpdateService();
		service.statuses = Map.of("plugin-catalogo", catalogOnly);
		GlobalSettingsController controller = new GlobalSettingsController(null, new FakeOsgi(), settings,
				new ThemeManager(null, settings), service);

		SwingUtilities.invokeAndWait(() -> controller.onInit(null));
		JPanel panel = controller.getPanel();
		JPanel catalogRow = findPluginRow(panel, "plugin-catalogo");

		assertNotNull(catalogRow);
		JButton installButton = findButton(catalogRow, "Instalar");
		assertNotNull(installButton);
		assertTrue(installButton.isEnabled());
		assertEquals(FlowLayout.RIGHT, ((FlowLayout) installButton.getParent().getLayout()).getAlignment());
		JLabel descriptionLabel = findComponents(catalogRow, JLabel.class).stream()
				.filter(label -> label.getText() != null && label.getText().startsWith("<html>")
						&& label.getText().contains("Plugin para validação"))
				.findFirst().orElse(null);
		assertNotNull(descriptionLabel);
		assertTrue(descriptionLabel.getText().contains("width:"));
		boolean noHorizontalScroll = findComponents(panel, JScrollPane.class).stream()
				.anyMatch(scroll -> scroll.getHorizontalScrollBarPolicy() == JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		assertTrue(noHorizontalScroll);
		assertNull(findButton(catalogRow, "Origem"));
	}

	@Test
	void pluginInstaladoNaoExibeBotaoOrigem() throws Exception {
		Plugin plugin = new Plugin("plugin-demo", "1.0.0", "STARTED", "Demo");
		plugin.setHomepage("https://example.com/plugin");
		JPanel row = findPluginRow(buildPluginsPanel(plugin, null), "plugin-demo");
		assertNotNull(row);
		assertNull(findButton(row, "Origem"));
		assertNotNull(findButton(row, "Remover"));
	}

	/**
	 * Verifica a lista única de plugins: o plugin instalado que também existe no
	 * catálogo aparece uma única vez, marcado como instalado e antes dos plugins
	 * disponíveis apenas no catálogo.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void listaUnicaInstaladosNoTopoEDesduplicados() throws Exception {
		PluginRelease releaseInstalado = new PluginRelease("plugin-demo", "1.0.0", "0.0.1",
				"https://example.github.io/plugin-demo/",
				"https://example.github.io/plugin-demo/plugin-demo-1.0.0.jar",
				"0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", 1024L,
				"Notas", Instant.parse("2026-12-15T12:00:00Z"), "Plugin Demo", "Demo instalado");
		PluginRelease releaseCatalogo = new PluginRelease("plugin-catalogo", "1.2.0", "0.0.1",
				"https://example.github.io/plugin-catalogo/",
				"https://example.github.io/plugin-catalogo/releases/plugin-catalogo-1.2.0.jar",
				"0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", 1024L,
				"Notas", Instant.parse("2026-12-15T12:00:00Z"), "Plugin Catálogo",
				"Plugin para validação e gráficos");
		PluginUpdateStatus statusInstalado = new PluginUpdateStatus("plugin-demo", "1.0.0", "1.0.0",
				false, false, List.of(), releaseInstalado, Instant.parse("2026-12-15T12:00:00Z"), null);
		PluginUpdateStatus statusCatalogo = new PluginUpdateStatus("plugin-catalogo", null, "1.2.0",
				false, false, List.of(), releaseCatalogo, Instant.parse("2026-12-15T12:00:00Z"), null);

		SettingsService settings = new InMemorySettings();
		FakeOsgi osgi = new FakeOsgi();
		osgi.plugins = List.of(new Plugin("plugin-demo", "1.0.0", "STARTED", "Demo"));
		FakeUpdateService service = new FakeUpdateService();
		service.statuses = Map.of("plugin-demo", statusInstalado, "plugin-catalogo", statusCatalogo);
		GlobalSettingsController controller = new GlobalSettingsController(null, osgi, settings,
				new ThemeManager(null, settings), service);

		SwingUtilities.invokeAndWait(() -> controller.onInit(null));
		JPanel panel = controller.getPanel();

		List<JPanel> rows = findComponents(panel, JPanel.class).stream()
				.filter(row -> row.getBorder() instanceof TitledBorder)
				.toList();
		long pluginDemoRows = rows.stream()
				.filter(row -> "plugin-demo".equals(((TitledBorder) row.getBorder()).getTitle()))
				.count();
		assertEquals(1, pluginDemoRows);

		JPanel installedRow = findPluginRow(panel, "plugin-demo");
		assertNotNull(installedRow);
		assertNull(findButton(installedRow, "Instalar"));
		assertNotNull(findButton(installedRow, "Remover"));

		JPanel catalogRow = findPluginRow(panel, "plugin-catalogo");
		assertNotNull(catalogRow);
		assertNotNull(findButton(catalogRow, "Instalar"));

		int installedIndex = rows.indexOf(installedRow);
		int catalogIndex = rows.indexOf(catalogRow);
		assertTrue(installedIndex >= 0);
		assertTrue(catalogIndex >= 0);
		assertTrue(installedIndex < catalogIndex);
	}

	/**
	 * Verifica os campos e a persistência da seção de aparência.
	 * <p>
	 * Cenário: painel de configurações globais inicializado. Ação: localiza campo
	 * de cabeçalho, combos de modo do menu, da janela e da largura, além de um
	 * spinner; verifica textos dos itens do combo; depois altera os valores e
	 * clica em salvar. Resultado esperado: os combos exibem os rótulos esperados,
	 * o spinner começa desabilitado no modo automático e fica habilitado no modo
	 * fixo, e as configurações armazenam cabeçalho, {@code "closed"},
	 * {@code "maximized"}, {@code "fixed"} e {@code "320"} nos respectivos nomes de
	 * chave.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void painelAparenciaPermiteAlterarCabecalhoEModoInicialDoMenu() throws Exception {
		InMemorySettings settings = new InMemorySettings();
		GlobalSettingsController controller = new GlobalSettingsController(null, new FakeOsgi(), settings,
				new ThemeManager(null, settings), new FakeUpdateService());

		SwingUtilities.invokeAndWait(() -> controller.onInit(null));
		JPanel panel = controller.getPanel();

		JTextField headerField = findComponents(panel, JTextField.class).stream()
				.filter(field -> AppearanceSettings.DEFAULT_HEADER_TEXT.equals(field.getText()))
				.findFirst().orElse(null);
		assertNotNull(headerField);
		JButton saveButton = findButton(panel, "Salvar");
		assertNotNull(saveButton);

		JComboBox<?> menuCombo = findComponents(panel, JComboBox.class).stream()
				.filter(combo -> combo.getItemCount() == 3
						&& combo.getItemAt(0) instanceof AppearanceSettings.MenuStartupMode)
				.findFirst().orElse(null);
		assertNotNull(menuCombo);
		assertEquals("Aberto", menuCombo.getItemAt(0).toString());
		assertEquals("Fechado", menuCombo.getItemAt(1).toString());
		assertEquals("Lembrar a última ação", menuCombo.getItemAt(2).toString());

		JComboBox<?> windowCombo = findComponents(panel, JComboBox.class).stream()
				.filter(combo -> combo.getItemCount() == 3
						&& combo.getItemAt(0) instanceof AppearanceSettings.WindowStartupMode)
				.findFirst().orElse(null);
		assertNotNull(windowCombo);
		assertEquals("Normal", windowCombo.getItemAt(0).toString());
		assertEquals("Maximizado", windowCombo.getItemAt(1).toString());
		assertEquals("Lembrar a última vez", windowCombo.getItemAt(2).toString());
		assertEquals(AppearanceSettings.WindowStartupMode.REMEMBER, windowCombo.getSelectedItem());

		JComboBox<?> widthModeCombo = findComponents(panel, JComboBox.class).stream()
				.filter(combo -> combo.getItemCount() == 2
						&& combo.getItemAt(0) instanceof AppearanceSettings.MenuWidthMode)
				.findFirst().orElse(null);
		assertNotNull(widthModeCombo);
		JSpinner widthSpinner = findComponents(panel, JSpinner.class).stream().findFirst().orElse(null);
		assertNotNull(widthSpinner);
		assertFalse(widthSpinner.isEnabled());

		SwingUtilities.invokeAndWait(() -> {
			headerField.setText("Meu Cabeçalho");
			saveButton.doClick();
			menuCombo.setSelectedItem(AppearanceSettings.MenuStartupMode.CLOSED);
			windowCombo.setSelectedItem(AppearanceSettings.WindowStartupMode.MAXIMIZED);
			widthModeCombo.setSelectedItem(AppearanceSettings.MenuWidthMode.FIXED);
			widthSpinner.setValue(320);
		});

		assertEquals("Meu Cabeçalho", settings.get(AppearanceSettings.NAMESPACE,
				AppearanceSettings.KEY_HEADER_TEXT, ""));
		assertEquals("closed", settings.get(AppearanceSettings.NAMESPACE,
				AppearanceSettings.KEY_MENU_STARTUP_MODE, ""));
		assertEquals("maximized", settings.get(AppearanceSettings.NAMESPACE,
				AppearanceSettings.KEY_WINDOW_STARTUP_MODE, ""));
		assertEquals("fixed", settings.get(AppearanceSettings.NAMESPACE,
				AppearanceSettings.KEY_MENU_WIDTH_MODE, ""));
		assertEquals("320", settings.get(AppearanceSettings.NAMESPACE,
				AppearanceSettings.KEY_MENU_WIDTH, ""));
		assertTrue(widthSpinner.isEnabled());
		controller.onDispose();
	}

	/**
	 * Verifica que uma seção contribuída por um plugin aparece e desaparece da
	 * tela aberta sem precisar sair e reabrir as configurações.
	 * <p>
	 * Cenário: tela de configurações inicializada sem contribuidores. Ação:
	 * registra um {@link SettingsContributor} a partir de outra thread, aguarda a
	 * atualização na EDT e depois o remove, aguardando novamente. Resultado
	 * esperado: o rótulo do campo contribuído aparece após o registro e some após
	 * a remoção.
	 * @throws Exception se a execução na EDT ou a thread auxiliar for interrompida
	 */
	@Test
	void contribuicaoDePluginApareceESomeComTelaAberta() throws Exception {
		InMemorySettings settings = new InMemorySettings();
		GlobalSettingsController controller = new GlobalSettingsController(null, new FakeOsgi(), settings,
				new ThemeManager(null, settings), new FakeUpdateService());
		SwingUtilities.invokeAndWait(() -> controller.onInit(null));
		JPanel panel = controller.getPanel();

		assertNull(findLabel(panel, "Opção do plugin"));
		SettingsContributor contributor = new SettingsContributor() {
			@Override
			public String id() {
				return "plugin-config";
			}

			@Override
			public String title() {
				return "Plugin Config";
			}

			@Override
			public List<com.dsg.nexusmod.ui.SettingsField> fields() {
				return List.of(com.dsg.nexusmod.ui.SettingsField.bool("ativo", "Opção do plugin", false));
			}
		};

		Thread registrar = new Thread(() -> settings.register(contributor));
		registrar.start();
		registrar.join();
		SwingUtilities.invokeAndWait(() -> {
		});

		assertNotNull(findLabel(panel, "Opção do plugin"));

		Thread remover = new Thread(() -> settings.unregister(contributor));
		remover.start();
		remover.join();
		SwingUtilities.invokeAndWait(() -> {
		});

		assertNull(findLabel(panel, "Opção do plugin"));
		controller.onDispose();
	}

	/**
	 * Verifica que uma seção contribuída com muitas opções ganha rolagem vertical
	 * em vez de ser cortada pela altura disponível.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void contribuicaoGrandeFicaDentroDeScrollVertical() throws Exception {
		InMemorySettings settings = new InMemorySettings();
		List<com.dsg.nexusmod.ui.SettingsField> fields = new ArrayList<>();
		for (int i = 0; i < 30; i++) {
			fields.add(com.dsg.nexusmod.ui.SettingsField.text("opcao" + i, "Opção " + i, ""));
		}
		SettingsContributor contributor = new SettingsContributor() {
			@Override
			public String id() {
				return "plugin-grande";
			}

			@Override
			public String title() {
				return "Plugin Grande";
			}

			@Override
			public List<com.dsg.nexusmod.ui.SettingsField> fields() {
				return fields;
			}
		};
		settings.register(contributor);
		GlobalSettingsController controller = new GlobalSettingsController(null, new FakeOsgi(), settings,
				new ThemeManager(null, settings), new FakeUpdateService());
		SwingUtilities.invokeAndWait(() -> controller.onInit(null));
		JPanel panel = controller.getPanel();

		JLabel primeiraOpcao = findLabel(panel, "Opção 0");
		assertNotNull(primeiraOpcao);
		JScrollPane scroll = findAncestorScrollPane(primeiraOpcao);
		assertNotNull(scroll);
		assertEquals(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, scroll.getVerticalScrollBarPolicy());
		assertEquals(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER, scroll.getHorizontalScrollBarPolicy());

		SwingUtilities.invokeAndWait(() -> {
			JList<?> sections = findComponents(panel, JList.class).get(0);
			sections.setSelectedIndex(sections.getModel().getSize() - 1);
			panel.setSize(700, 360);
			layoutTree(panel);
		});

		JScrollBar vertical = scroll.getVerticalScrollBar();
		assertTrue(vertical.getModel().getMaximum() > vertical.getModel().getExtent());
		controller.onDispose();
	}

	/**
	 * Monta o painel de plugins com um plugin instalado e um status controlado.
	 * @param plugin plugin que será exibido pelo {@link FakeOsgi}
	 * @param status status de atualização retornado pelo {@link FakeUpdateService}
	 * @return painel de configurações gerado pelo controller
	 * @throws Exception se a execução na EDT for interrompida
	 */
	private JPanel buildPluginsPanel(Plugin plugin, PluginUpdateStatus status) throws Exception {
		SettingsService settings = new InMemorySettings();
		FakeOsgi osgi = new FakeOsgi();
		osgi.plugins = List.of(plugin);
		FakeUpdateService service = new FakeUpdateService();
		service.status = status;
		GlobalSettingsController controller = new GlobalSettingsController(null, osgi, settings,
				new ThemeManager(null, settings), service);
		SwingUtilities.invokeAndWait(() -> controller.onInit(null));
		return controller.getPanel();
	}

	/**
	 * Procura um botão pelo texto exato em uma árvore de componentes.
	 * @param root componente raiz da busca
	 * @param text texto do botão procurado
	 * @return o primeiro botão encontrado, ou {@code null} se não houver
	 */
	private static JButton findButton(Container root, String text) {
		for (JButton button : findComponents(root, JButton.class)) {
			if (text.equals(button.getText())) {
				return button;
			}
		}
		return null;
	}

	/**
	 * Localiza um rótulo com o texto exato informado em uma árvore de componentes.
	 * @param root componente raiz da busca
	 * @param text texto procurado
	 * @return o primeiro rótulo encontrado, ou {@code null} se não houver
	 */
	private static JLabel findLabel(Container root, String text) {
		for (JLabel label : findComponents(root, JLabel.class)) {
			if (text.equals(label.getText())) {
				return label;
			}
		}
		return null;
	}

	/**
	 * Localiza a linha (painel com borda titulada) correspondente a um plugin.
	 * @param root componente raiz da busca
	 * @param pluginId identificador exibido no título da borda
	 * @return o painel da linha do plugin, ou {@code null} se não encontrado
	 */
	private static JPanel findPluginRow(Container root, String pluginId) {
		for (JPanel panel : findComponents(root, JPanel.class)) {
			if (panel.getBorder() instanceof TitledBorder border && pluginId.equals(border.getTitle())) {
				return panel;
			}
		}
		return null;
	}

	/**
	 * Procura o {@link JScrollPane} ancestral mais próximo de um componente.
	 * @param component componente de origem
	 * @return o scroll pane ancestral, ou {@code null} se não houver
	 */
	private static JScrollPane findAncestorScrollPane(Component component) {
		Container parent = component.getParent();
		while (parent != null) {
			if (parent instanceof JScrollPane scroll) {
				return scroll;
			}
			parent = parent.getParent();
		}
		return null;
	}

	/**
	 * Executa o layout manualmente na árvore de componentes visíveis.
	 * @param container contêiner raiz
	 */
	private static void layoutTree(Container container) {
		container.doLayout();
		for (Component child : container.getComponents()) {
			if (child instanceof Container nested && child.isVisible()) {
				layoutTree(nested);
			}
		}
	}

	/**
	 * Busca recursivamente todos os componentes de um determinado tipo.
	 * @param <T> tipo dos componentes procurados
	 * @param root componente raiz da busca
	 * @param type classe do tipo procurado
	 * @return lista com todos os componentes encontrados
	 */
	private static <T extends Component> List<T> findComponents(Container root, Class<T> type) {
		List<T> found = new ArrayList<>();
		for (Component child : root.getComponents()) {
			if (type.isInstance(child)) {
				found.add(type.cast(child));
			}
			if (child instanceof Container container) {
				found.addAll(findComponents(container, type));
			}
		}
		return found;
	}

	/**
	 * Implementação em memória de {@link SettingsService} que também contabiliza
	 * chamadas de gravação, permitindo verificar gravações repetidas.
	 */
	private static final class InMemorySettings implements SettingsService {

		/** Mapa de valores por namespace de plugin e chave. */
		private final Map<String, Map<String, String>> values = new java.util.LinkedHashMap<>();
		/** Contador de chamadas ao método {@link #set(String, String, String)}. */
		private int setCalls;
		/** Contribuidores de configurações registrados pelo teste. */
		private final List<SettingsContributor> contributors = new CopyOnWriteArrayList<>();
		/** Listeners notificados quando os contribuidores mudam. */
		private final List<Runnable> contributorListeners = new CopyOnWriteArrayList<>();

		/**
		 * Obtém um valor armazenado ou o padrão informado.
		 * @param pluginId namespace do plugin
		 * @param key chave da configuração
		 * @param defaultValue valor retornado quando ausente
		 * @return valor armazenado ou {@code defaultValue}
		 */
		@Override
		public String get(String pluginId, String key, String defaultValue) {
			Map<String, String> map = values.get(pluginId);
			if (map == null) {
				return defaultValue;
			}
			return map.getOrDefault(key, defaultValue);
		}

		/**
		 * Armazena um valor no namespace do plugin e incrementa o contador de
		 * gravações.
		 * @param pluginId namespace do plugin
		 * @param key chave da configuração
		 * @param value valor a armazenar
		 */
		@Override
		public void set(String pluginId, String key, String value) {
			setCalls++;
			values.computeIfAbsent(pluginId, k -> new java.util.LinkedHashMap<>()).put(key, value);
		}

		/**
		 * Retorna um mapa vazio, pois os testes não consultam o conjunto completo.
		 * @param pluginId namespace do plugin
		 * @return mapa vazio
		 */
		@Override
		public Map<String, String> getAll(String pluginId) {
			return Map.of();
		}

		/**
		 * Registra um contribuidor e notifica os listeners.
		 * @param contributor contribuidor de configurações
		 */
		@Override
		public void register(SettingsContributor contributor) {
			if (contributor != null) {
				contributors.add(contributor);
				contributorListeners.forEach(Runnable::run);
			}
		}

		/**
		 * Remove um contribuidor e notifica os listeners.
		 * @param contributor contribuidor a remover
		 */
		@Override
		public void unregister(SettingsContributor contributor) {
			if (contributor != null && contributors.remove(contributor)) {
				contributorListeners.forEach(Runnable::run);
			}
		}

		/**
		 * Retorna os contribuidores registrados.
		 * @return nova lista com os contribuidores ativos
		 */
		@Override
		public List<SettingsContributor> getContributors() {
			return new ArrayList<>(contributors);
		}

		/**
		 * Registra um listener de mudanças nos contribuidores.
		 * @param listener callback a registrar
		 */
		@Override
		public void addContributorsListener(Runnable listener) {
			if (listener != null) {
				contributorListeners.add(listener);
			}
		}

		/**
		 * Remove um listener de mudanças nos contribuidores.
		 * @param listener callback a remover
		 */
		@Override
		public void removeContributorsListener(Runnable listener) {
			if (listener != null) {
				contributorListeners.remove(listener);
			}
		}
	}

	/**
	 * Implementação falsa de {@link PluginManagementUseCase} que devolve uma lista
	 * configurável de plugins e ignora operações de instalação e estado.
	 */
	private static final class FakeOsgi implements PluginManagementUseCase {

		/** Lista de plugins retornada por {@link #bundles()} e {@link #availablePlugins()}. */
		private List<Plugin> plugins = List.of();

		/**
		 * Retorna os bundles (plugins) configurados.
		 * @return lista de plugins configurada
		 */
		@Override
		public List<Plugin> bundles() {
			return plugins;
		}

		/**
		 * Retorna os plugins disponíveis (mesma lista configurada).
		 * @return lista de plugins configurada
		 */
		@Override
		public List<Plugin> availablePlugins() {
			return plugins;
		}

		/**
		 * Ignora a cópia de bundle de instalação.
		 * @param canonicalPath caminho canônico do arquivo do plugin
		 */
		@Override
		public void copyInstallBundle(String canonicalPath) {
		}

		/**
		 * Ignora a desativação de plugin.
		 * @param pluginId identificador do plugin
		 */
		@Override
		public void disablePlugin(String pluginId) {
		}

		/**
		 * Ignora a ativação de plugin.
		 * @param pluginId identificador do plugin
		 */
		@Override
		public void enablePlugin(String pluginId) {
		}

		/**
		 * Informa que nenhum plugin está desativado.
		 * @param pluginId identificador do plugin
		 * @return sempre {@code false}
		 */
		@Override
		public boolean isPluginDisabled(String pluginId) {
			return false;
		}

		/**
		 * Ignora a exclusão de bundle.
		 * @param pluginId identificador do plugin
		 */
		@Override
		public void deleteBundle(String pluginId) {
		}

		/**
		 * Retorna {@code null}, pois os testes não usam o serviço de instalação.
		 * @return sempre {@code null}
		 */
		@Override
		public com.dsg.nexusmod.osgi.PluginInstallService installService() {
			return null;
		}
	}

	/**
	 * Implementação falsa de {@link PluginUpdateService} para os testes do
	 * controller de configurações.
	 * <p>
	 * Mantém a lista de listeners registrados, permite configurar status
	 * individuais ou um mapa de status e retorna futuros concluídos para operações
	 * assíncronas.
	 */
	private static final class FakeUpdateService implements PluginUpdateService {

		/** Listeners de status registrados pelo controller. */
		private final List<Consumer<PluginUpdateStatus>> listeners = new CopyOnWriteArrayList<>();
		/** URL de catálogo atualmente configurada. */
		private String catalogUrl = CATALOG_URL;
		/** Status único retornado por {@link #statusOf(String)}. */
		private PluginUpdateStatus status;
		/** Mapa de status por plugin retornado por {@link #statuses()}. */
		private Map<String, PluginUpdateStatus> statuses = Map.of();

		/**
		 * Retorna a URL padrão do catálogo.
		 * @return URL fixa {@link #CATALOG_URL}
		 */
		@Override
		public String defaultCatalogUrl() {
			return CATALOG_URL;
		}

		/**
		 * Retorna a URL de catálogo configurada.
		 * @return URL de catálogo atual
		 */
		@Override
		public String getCatalogUrl() {
			return catalogUrl;
		}

		/**
		 * Define a URL de catálogo.
		 * @param url nova URL de catálogo
		 */
		@Override
		public void setCatalogUrl(String url) {
			catalogUrl = url;
		}

		/**
		 * Ignora a inicialização do serviço.
		 */
		@Override
		public void start() {
		}

		/**
		 * Retorna um futuro concluído simulando a verificação de atualizações.
		 * @param manual indica verificação manual
		 * @return futuro concluído com {@code null}
		 */
		@Override
		public CompletableFuture<Void> checkForUpdates(boolean manual) {
			return CompletableFuture.completedFuture(null);
		}

		/**
		 * Retorna o status configurado para o plugin, se o id corresponder.
		 * @param pluginId identificador do plugin
		 * @return status do plugin ou {@code null}
		 */
		@Override
		public PluginUpdateStatus statusOf(String pluginId) {
			if (status != null && pluginId != null && pluginId.equals(status.pluginId())) {
				return status;
			}
			return null;
		}

		/**
		 * Retorna o mapa de status configurado, ou um mapa derivado do status único.
		 * @return mapa de status por plugin
		 */
		@Override
		public Map<String, PluginUpdateStatus> statuses() {
			if (!statuses.isEmpty()) {
				return statuses;
			}
			if (status != null) {
				return Map.of(status.pluginId(), status);
			}
			return Map.of();
		}

		/**
		 * Registra um listener de status.
		 * @param listener listener a adicionar
		 */
		@Override
		public void addListener(Consumer<PluginUpdateStatus> listener) {
			listeners.add(listener);
		}

		/**
		 * Remove um listener de status.
		 * @param listener listener a remover
		 */
		@Override
		public void removeListener(Consumer<PluginUpdateStatus> listener) {
			listeners.remove(listener);
		}

		/**
		 * Retorna um futuro concluído simulando a atualização do plugin.
		 * @param pluginId identificador do plugin
		 * @param progress callback de progresso do download
		 * @return futuro concluído com {@code null}
		 */
		@Override
		public CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress) {
			return CompletableFuture.completedFuture(null);
		}

		/**
		 * Retorna um futuro concluído simulando a instalação do plugin.
		 * @param pluginId identificador do plugin
		 * @param progress callback de progresso do download
		 * @return futuro concluído com {@code null}
		 */
		@Override
		public CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress) {
			return CompletableFuture.completedFuture(null);
		}

		/**
		 * Retorna um futuro concluído simulando o rollback do plugin.
		 * @param pluginId identificador do plugin
		 * @param targetVersion versão de destino
		 * @return futuro concluído com {@code null}
		 */
		@Override
		public CompletableFuture<Void> rollback(String pluginId, String targetVersion) {
			return CompletableFuture.completedFuture(null);
		}

		/**
		 * Retorna uma lista vazia de versões elegíveis para rollback.
		 * @param pluginId identificador do plugin
		 * @return lista vazia
		 */
		@Override
		public List<String> rollbackVersions(String pluginId) {
			return List.of();
		}

		/**
		 * Ignora o fechamento do serviço.
		 */
		@Override
		public void close() {
		}
	}
}
