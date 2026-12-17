package com.dsg.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.application.PluginManagementUseCase;
import com.dsg.nexusmod.events.OpenObservabilityRequested;
import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.SidePanelMode;
import com.dsg.ui.observability.ObservabilityPanelController;
import com.formdev.flatlaf.FlatDarculaLaf;

/**
 * Testes do painel lateral flutuante de observabilidade.
 * <p>
 * Valida que o evento {@link OpenObservabilityRequested} alterna o painel
 * registrado pelo {@link AppController} no modo {@link SidePanelMode#OVERLAY} e
 * que o controller do painel inicia e interrompe seu ciclo de vida sem falhas.
 */
class ObservabilityPanelTest {

	/**
	 * Verifica que o evento de observabilidade abre e fecha o painel overlay.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void eventoAbreEFechaPainelOverlay() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			HostEventBus bus = new HostEventBus();
			AppController root = new AppController(app, null, bus);
			root.setAppServices(new FakePluginManagement(), new FakeSettings());

			assertTrue(app.hasSidePanel(AppController.OBSERVABILITY_SIDE_PANEL_ID));
			assertFalse(app.isSidePanelOpen());

			bus.publish(new OpenObservabilityRequested());
			assertTrue(app.isSidePanelOpen());
			assertEquals(AppController.OBSERVABILITY_SIDE_PANEL_ID, app.getActiveSidePanelId());
			assertEquals(SidePanelMode.OVERLAY, app.getActiveSidePanelMode());

			bus.publish(new OpenObservabilityRequested());
			assertFalse(app.isSidePanelOpen());
		});
	}

	/**
	 * Verifica que o evento de configurações abre e fecha o painel overlay mais
	 * largo que o de observabilidade.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void eventoAbreEFechaPainelDeConfiguracoesMaisLargo() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			HostEventBus bus = new HostEventBus();
			AppController root = new AppController(app, null, bus);
			root.setAppServices(new FakePluginManagement(), new FakeSettings());

			assertTrue(app.hasSidePanel(AppController.SETTINGS_SIDE_PANEL_ID));
			assertFalse(app.isSidePanelOpen());

			bus.publish(new OpenSettingsRequested());
			assertTrue(app.isSidePanelOpen());
			assertEquals(AppController.SETTINGS_SIDE_PANEL_ID, app.getActiveSidePanelId());
			assertEquals(SidePanelMode.OVERLAY, app.getActiveSidePanelMode());
			assertEquals(900, app.getSidePanelWidth(AppController.SETTINGS_SIDE_PANEL_ID));

			bus.publish(new OpenSettingsRequested());
			assertFalse(app.isSidePanelOpen());
		});
	}

	/**
	 * Verifica que o controller do painel expõe o painel e aceita os hooks de
	 * ciclo de vida.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void controllerIniciaEInterrompeMetricas() throws Exception {
		onEdt(() -> {
			ObservabilityPanelController controller = new ObservabilityPanelController(new FakePluginManagement());
			JPanel panel = controller.getPanel();
			assertNotNull(panel);
			controller.onChange(null);
			controller.onHide();
			controller.onDispose();
		});
	}

	/**
	 * Executa um trecho de código na EDT e propaga falhas ocorridas lá.
	 * @param runnable trecho a executar
	 * @throws Exception se a chamada à EDT for interrompida
	 */
	private static void onEdt(ThrowingRunnable runnable) throws Exception {
		AtomicReference<Throwable> failure = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			try {
				runnable.run();
			} catch (Throwable t) {
				failure.set(t);
			}
		});
		if (failure.get() != null) {
			if (failure.get() instanceof AssertionError error) {
				throw error;
			}
			throw new AssertionError(failure.get());
		}
	}

	/**
	 * Abstração funcional para trechos que podem lançar exceções verificadas.
	 */
	private interface ThrowingRunnable {
		/**
		 * Executa o trecho.
		 * @throws Exception em caso de falha
		 */
		void run() throws Exception;
	}

	/**
	 * Implementação mínima de {@link PluginManagementUseCase} para os testes.
	 */
	private static final class FakePluginManagement implements PluginManagementUseCase {

		/**
		 * @return lista vazia de bundles
		 */
		@Override
		public List<Plugin> bundles() {
			return List.of();
		}

		/**
		 * @return lista vazia de plugins disponíveis
		 */
		@Override
		public List<Plugin> availablePlugins() {
			return List.of();
		}

		/**
		 * @param canonicalPath caminho canônico
		 */
		@Override
		public void copyInstallBundle(String canonicalPath) {
		}

		/**
		 * @param pluginId identificador do plugin
		 */
		@Override
		public void disablePlugin(String pluginId) {
		}

		/**
		 * @param pluginId identificador do plugin
		 */
		@Override
		public void enablePlugin(String pluginId) {
		}

		/**
		 * @param pluginId identificador do plugin
		 * @return sempre {@code false}
		 */
		@Override
		public boolean isPluginDisabled(String pluginId) {
			return false;
		}

		/**
		 * @param pluginId identificador do plugin
		 */
		@Override
		public void deleteBundle(String pluginId) {
		}

		/**
		 * @return sempre {@code null}
		 */
		@Override
		public PluginInstallService installService() {
			return null;
		}
	}

	/**
	 * Implementação em memória mínima de {@link SettingsService} para os testes.
	 */
	private static final class FakeSettings implements SettingsService {

		/**
		 * @param pluginId namespace
		 * @param key chave
		 * @param defaultValue valor padrão
		 * @return valor padrão
		 */
		@Override
		public String get(String pluginId, String key, String defaultValue) {
			return defaultValue;
		}

		/**
		 * @param pluginId namespace
		 * @param key chave
		 * @param value valor
		 */
		@Override
		public void set(String pluginId, String key, String value) {
		}

		/**
		 * @param pluginId namespace
		 * @return mapa vazio
		 */
		@Override
		public Map<String, String> getAll(String pluginId) {
			return Map.of();
		}

		/**
		 * @param contributor contribuidor
		 */
		@Override
		public void register(SettingsContributor contributor) {
		}

		/**
		 * @return lista vazia
		 */
		@Override
		public List<SettingsContributor> getContributors() {
			return List.of();
		}
	}
}
