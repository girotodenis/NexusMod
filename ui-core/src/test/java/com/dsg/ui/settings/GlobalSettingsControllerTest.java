package com.dsg.ui.settings;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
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
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.TitledBorder;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.DownloadProgress;
import com.dsg.nexusmod.updates.PluginRelease;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateStatus;
import com.dsg.ui.theme.ThemeManager;

class GlobalSettingsControllerTest {

	private static final String CATALOG_URL = "https://example.github.io/catalog.xml";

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

	@Test
	void painelListaPluginsDisponiveisNoCatalogoComBotaoInstalar() throws Exception {
		PluginRelease release = new PluginRelease("plugin-catalogo", "1.2.0", "0.0.1",
				"https://example.github.io/plugin-catalogo/",
				"https://example.github.io/plugin-catalogo/releases/plugin-catalogo-1.2.0.jar",
				"0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", 1024L,
				"Notas", Instant.parse("2026-12-15T12:00:00Z"), "Plugin Catálogo",
				"Plugin publicado no catálogo");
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
		assertNotNull(findButton(catalogRow, "Instalar"));
		assertTrue(findButton(catalogRow, "Instalar").isEnabled());
		assertNotNull(findButton(catalogRow, "Origem"));
	}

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

	private static JButton findButton(Container root, String text) {
		for (JButton button : findComponents(root, JButton.class)) {
			if (text.equals(button.getText())) {
				return button;
			}
		}
		return null;
	}

	private static JPanel findPluginRow(Container root, String pluginId) {
		for (JPanel panel : findComponents(root, JPanel.class)) {
			if (panel.getBorder() instanceof TitledBorder border && pluginId.equals(border.getTitle())) {
				return panel;
			}
		}
		return null;
	}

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

	private static final class InMemorySettings implements SettingsService {

		private final Map<String, Map<String, String>> values = new java.util.LinkedHashMap<>();
		private int setCalls;

		@Override
		public String get(String pluginId, String key, String defaultValue) {
			Map<String, String> map = values.get(pluginId);
			if (map == null) {
				return defaultValue;
			}
			return map.getOrDefault(key, defaultValue);
		}

		@Override
		public void set(String pluginId, String key, String value) {
			setCalls++;
			values.computeIfAbsent(pluginId, k -> new java.util.LinkedHashMap<>()).put(key, value);
		}

		@Override
		public Map<String, String> getAll(String pluginId) {
			return Map.of();
		}

		@Override
		public void register(SettingsContributor contributor) {
		}

		@Override
		public List<SettingsContributor> getContributors() {
			return List.of();
		}
	}

	private static final class FakeOsgi implements OSGiFramework {

		private List<Plugin> plugins = List.of();

		@Override
		public void start() {
		}

		@Override
		public void stop() {
		}

		@Override
		public String installBundle(String directoryPath, boolean started) {
			return null;
		}

		@Override
		public void registerPlugin(Class classPlugin, BiConsumer putter) {
		}

		@Override
		public void stopBundle(String bundleId) {
		}

		@Override
		public void restartBundle(String bundleId) {
		}

		@Override
		public void deleteBundle(String pluginId) {
		}

		@Override
		public void uninstallBundle(String bundleId) {
		}

		@Override
		public void disablePlugin(String pluginId) {
		}

		@Override
		public void enablePlugin(String pluginId) {
		}

		@Override
		public boolean isPluginDisabled(String pluginId) {
			return false;
		}

		@Override
		public List<Plugin> bundles() {
			return plugins;
		}

		@Override
		public List<Plugin> availablePlugins() {
			return plugins;
		}

		@Override
		public void loadPlugins() {
		}

		@Override
		public void copyInstallBundle(String canonicalPath) {
		}
	}

	private static final class FakeUpdateService implements PluginUpdateService {

		private final List<Consumer<PluginUpdateStatus>> listeners = new CopyOnWriteArrayList<>();
		private String catalogUrl = CATALOG_URL;
		private PluginUpdateStatus status;
		private Map<String, PluginUpdateStatus> statuses = Map.of();

		@Override
		public String defaultCatalogUrl() {
			return CATALOG_URL;
		}

		@Override
		public String getCatalogUrl() {
			return catalogUrl;
		}

		@Override
		public void setCatalogUrl(String url) {
			catalogUrl = url;
		}

		@Override
		public void start() {
		}

		@Override
		public CompletableFuture<Void> checkForUpdates(boolean manual) {
			return CompletableFuture.completedFuture(null);
		}

		@Override
		public PluginUpdateStatus statusOf(String pluginId) {
			if (status != null && pluginId != null && pluginId.equals(status.pluginId())) {
				return status;
			}
			return null;
		}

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

		@Override
		public void addListener(Consumer<PluginUpdateStatus> listener) {
			listeners.add(listener);
		}

		@Override
		public void removeListener(Consumer<PluginUpdateStatus> listener) {
			listeners.remove(listener);
		}

		@Override
		public CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress) {
			return CompletableFuture.completedFuture(null);
		}

		@Override
		public CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress) {
			return CompletableFuture.completedFuture(null);
		}

		@Override
		public CompletableFuture<Void> rollback(String pluginId, String targetVersion) {
			return CompletableFuture.completedFuture(null);
		}

		@Override
		public List<String> rollbackVersions(String pluginId) {
			return List.of();
		}

		@Override
		public void close() {
		}
	}
}
