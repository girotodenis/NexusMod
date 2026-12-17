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
import com.dsg.nexusmod.telemetry.TelemetryStatus;
import com.dsg.nexusmod.telemetry.TelemetryStatusProvider;
import com.dsg.ui.observability.ObservabilityPanel;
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
	 * Verifica que a largura escolhida pelo usuário para as configurações é
	 * persistida e restaurada em uma nova sessão.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void larguraDasConfiguracoesEhPersistidaERestaurada() throws Exception {
		onEdt(() -> {
			FakeSettings settings = new FakeSettings();
			JPanelApp firstApp = new JPanelApp(FlatDarculaLaf.class);
			HostEventBus firstBus = new HostEventBus();
			AppController firstRoot = new AppController(firstApp, null, firstBus);
			firstRoot.setAppServices(new FakePluginManagement(), settings);
			firstBus.publish(new OpenSettingsRequested());
			assertEquals(900, firstApp.getSidePanelWidth(AppController.SETTINGS_SIDE_PANEL_ID));

			java.awt.Component handle = findComponentByName(
					firstApp.getWorkspace().getOverlayLayer(), "sidePanelResizeHandle");
			assertNotNull(handle);
			handle.dispatchEvent(mouseAt(handle, java.awt.event.MouseEvent.MOUSE_PRESSED, 1000));
			handle.dispatchEvent(mouseAt(handle, java.awt.event.MouseEvent.MOUSE_DRAGGED, 1200));
			handle.dispatchEvent(mouseAt(handle, java.awt.event.MouseEvent.MOUSE_RELEASED, 1200));
			assertEquals(700, firstApp.getSidePanelWidth(AppController.SETTINGS_SIDE_PANEL_ID));
			assertEquals("700", settings.get("system", "sidePanel.settings.width", ""));

			JPanelApp secondApp = new JPanelApp(FlatDarculaLaf.class);
			HostEventBus secondBus = new HostEventBus();
			AppController secondRoot = new AppController(secondApp, null, secondBus);
			secondRoot.setAppServices(new FakePluginManagement(), settings);
			secondBus.publish(new OpenSettingsRequested());
			assertEquals(700, secondApp.getSidePanelWidth(AppController.SETTINGS_SIDE_PANEL_ID));
		});
	}

	/**
	 * Localiza recursivamente um componente pelo nome.
	 * @param root componente raiz
	 * @param name nome procurado
	 * @return componente encontrado ou {@code null}
	 */
	private static java.awt.Component findComponentByName(java.awt.Component root, String name) {
		if (name.equals(root.getName())) {
			return root;
		}
		if (root instanceof java.awt.Container container) {
			for (java.awt.Component child : container.getComponents()) {
				java.awt.Component found = findComponentByName(child, name);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}

	/**
	 * Cria um evento de mouse com coordenada absoluta simulada.
	 * @param source componente alvo
	 * @param id tipo do evento
	 * @param screenX coordenada X absoluta
	 * @return evento de mouse
	 */
	private static java.awt.event.MouseEvent mouseAt(java.awt.Component source, int id, int screenX) {
		return new java.awt.event.MouseEvent(source, id, System.currentTimeMillis(),
				java.awt.event.MouseEvent.BUTTON1_DOWN_MASK, 2, 10, 1, false,
				java.awt.event.MouseEvent.BUTTON1) {
			/**
			 * Retorna a coordenada X absoluta simulada.
			 * @return coordenada X
			 */
			@Override
			public int getXOnScreen() {
				return screenX;
			}
		};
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
	 * Verifica que o painel de observabilidade exibe exportadores, publicados,
	 * descartados, falhas e quarentena a partir do provedor de status.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void painelExibeStatusDeTelemetria() throws Exception {
		onEdt(() -> {
			TelemetryStatus status = new TelemetryStatus(2, 1, 5, 3, 7, 1, 4);
			ObservabilityPanel panel = new ObservabilityPanel(new FakePluginManagement(),
					(TelemetryStatusProvider) () -> status);
			panel.start();
			try {
				java.awt.Component label = findLabelContaining(panel, "exportador");
				assertNotNull(label);
				String text = ((javax.swing.JLabel) label).getText();
				assertTrue(text.contains("2 exportador(es)"), text);
				assertTrue(text.contains("8 publicados"), text);
				assertTrue(text.contains("7 descartados"), text);
				assertTrue(text.contains("1 falhas"), text);
				assertTrue(text.contains("1 em quarentena"), text);
			} finally {
				panel.stop();
			}
			ObservabilityPanelController controller = new ObservabilityPanelController(new FakePluginManagement(),
					() -> status);
			assertNotNull(controller.getPanel());
		});
	}

	/**
	 * Localiza recursivamente um rótulo cujo texto contenha o trecho informado.
	 * @param root componente raiz
	 * @param fragment trecho procurado
	 * @return componente encontrado ou {@code null}
	 */
	private static java.awt.Component findLabelContaining(java.awt.Component root, String fragment) {
		if (root instanceof javax.swing.JLabel label && label.getText() != null
				&& label.getText().contains(fragment)) {
			return label;
		}
		if (root instanceof java.awt.Container container) {
			for (java.awt.Component child : container.getComponents()) {
				java.awt.Component found = findLabelContaining(child, fragment);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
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

		/** Valores armazenados por namespace e chave. */
		private final Map<String, Map<String, String>> values = new java.util.HashMap<>();

		/**
		 * @param pluginId namespace
		 * @param key chave
		 * @param defaultValue valor padrão
		 * @return valor armazenado ou padrão
		 */
		@Override
		public String get(String pluginId, String key, String defaultValue) {
			Map<String, String> map = values.get(pluginId);
			return map == null ? defaultValue : map.getOrDefault(key, defaultValue);
		}

		/**
		 * @param pluginId namespace
		 * @param key chave
		 * @param value valor
		 */
		@Override
		public void set(String pluginId, String key, String value) {
			values.computeIfAbsent(pluginId, k -> new java.util.HashMap<>()).put(key, value);
		}

		/**
		 * @param pluginId namespace
		 * @return valores armazenados no namespace
		 */
		@Override
		public Map<String, String> getAll(String pluginId) {
			Map<String, String> map = values.get(pluginId);
			return map == null ? Map.of() : Map.copyOf(map);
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
