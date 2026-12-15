package com.dsg.ui.settings;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.DownloadProgress;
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

	private static final class InMemorySettings implements SettingsService {

		@Override
		public String get(String pluginId, String key, String defaultValue) {
			return defaultValue;
		}

		@Override
		public void set(String pluginId, String key, String value) {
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
			return List.of();
		}

		@Override
		public List<Plugin> availablePlugins() {
			return List.of();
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
			return null;
		}

		@Override
		public Map<String, PluginUpdateStatus> statuses() {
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
