package com.dsg.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.ui.OnChange;
import com.dsg.nexusmod.ui.OnDispose;
import com.dsg.nexusmod.ui.OnHide;
import com.dsg.nexusmod.ui.OnInit;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.SidePanelContributor;
import com.dsg.nexusmod.ui.SidePanelMode;
import com.dsg.ui.icons.AppIcon;
import com.dsg.ui.icons.AppIcons;
import com.formdev.flatlaf.FlatDarculaLaf;

class SidePanelTest {

	@Test
	void dockedEncolheERestauraConteudo() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			layout(app, 1000, 700);
			Rectangle before = app.getContentPanel().getBounds();

			app.addSidePanel(contributor("dock", "Dock", SidePanelMode.DOCKED), "plugin",
					new JPanel());
			app.openSidePanel("dock");
			layout(app, 1000, 700);

			JSplitPane split = app.getSidePanelSplitPane();
			assertNotNull(split);
			assertTrue(app.isSidePanelOpen());
			assertTrue(app.getContentPanel().getWidth() < before.width);
			assertTrue(split.getDividerLocation() > 0);

			app.closeSidePanel();
			layout(app, 1000, 700);
			assertNull(app.getSidePanelSplitPane());
			assertFalse(app.isSidePanelOpen());
			assertEquals(before, app.getContentPanel().getBounds());
		});
	}

	@Test
	void overlayNaoAlteraBoundsDoConteudo() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			layout(app, 1000, 700);
			Rectangle before = app.getContentPanel().getBounds();

			app.addSidePanel(overlayContributor("over", "Overlay"), "plugin", new JPanel());
			app.openSidePanel("over");
			layout(app, 1000, 700);

			assertEquals(before, app.getContentPanel().getBounds());
			assertTrue(app.getWorkspace().getOverlayLayer().isVisible());
			assertEquals(1, app.getWorkspace().getOverlayLayer().getComponentCount());
			int overlayWidth = app.getWorkspace().getOverlayLayer().getWidth();
			assertTrue(overlayWidth >= 280);
			assertEquals(app.getWorkspace().getWidth(),
					app.getWorkspace().getOverlayLayer().getBounds().x + overlayWidth);

			app.closeSidePanel();
			layout(app, 1000, 700);
			assertFalse(app.getWorkspace().getOverlayLayer().isVisible());
			assertEquals(0, app.getWorkspace().getOverlayLayer().getComponentCount());
			assertEquals(before, app.getContentPanel().getBounds());
		});
	}

	@Test
	void colapsoViraFaixaEExpandirVoltaAoDock() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			layout(app, 1000, 700);
			int initialWidth = app.getContentPanel().getWidth();
			app.addSidePanel(contributor("dock", "Dock", SidePanelMode.DOCKED), "plugin",
					new JPanel());
			app.openSidePanel("dock");
			layout(app, 1000, 700);

			app.collapseSidePanel();
			layout(app, 1000, 700);
			assertTrue(app.isSidePanelOpen());
			assertTrue(app.isSidePanelCollapsed());
			assertNull(app.getSidePanelSplitPane());
			assertEquals(initialWidth - 36, app.getContentPanel().getWidth());

			JLabel strip = findLabelByTooltip(app, "Dock");
			assertNotNull(strip);
			click(strip);
			layout(app, 1000, 700);
			assertFalse(app.isSidePanelCollapsed());
			assertNotNull(app.getSidePanelSplitPane());
		});
	}

	@Test
	void naoColapsavelNaoMostraMetodoDeRecolher() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			layout(app, 1000, 700);
			SidePanelContributor contributor = new TestContributor("fixo", "Fixo", SidePanelMode.DOCKED) {
				@Override
				public boolean collapsible() {
					return false;
				}
			};
			app.addSidePanel(contributor, "plugin", new JPanel());
			app.openSidePanel("fixo");
			layout(app, 1000, 700);

			assertTrue(app.isSidePanelOpen());
			assertFalse(app.isSidePanelCollapsible());
			assertNull(findButtonByTooltip(app, "Recolher painel"));
			assertNotNull(findButtonByTooltip(app, "Fechar painel"));

			app.collapseSidePanel();
			assertFalse(app.isSidePanelCollapsed());
			app.closeSidePanel();
			layout(app, 1000, 700);
			assertFalse(app.isSidePanelOpen());
		});
	}

	@Test
	void larguraRespeitaMinimoMaximoEDefaultDaJanela() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			layout(app, 1000, 700);
			SidePanelContributor limited = new TestContributor("limitado", "Limitado", SidePanelMode.DOCKED) {
				@Override
				public int preferredWidth() {
					return 300;
				}

				@Override
				public int minWidth() {
					return 220;
				}

				@Override
				public int maxWidth() {
					return 420;
				}
			};
			app.addSidePanel(limited, "plugin", new JPanel());
			app.openSidePanel("limitado");
			layout(app, 1000, 700);

			JSplitPane split = app.getSidePanelSplitPane();
			assertNotNull(split);
			assertEquals(300, app.getSidePanelWidth("limitado"));

			split.setDividerLocation(0);
			assertEquals(420, app.getSidePanelWidth("limitado"));

			split.setDividerLocation(1000);
			assertEquals(220, app.getSidePanelWidth("limitado"));

			app.closeSidePanel();
			layout(app, 1000, 700);

			app.addSidePanel(overlayContributor("default-max", "DefaultMax"), "plugin", new JPanel());
			app.openSidePanel("default-max");
			layout(app, 1000, 700);
			app.setSidePanelWidth("default-max", 900);
			assertEquals(500, app.getSidePanelWidth("default-max"));
		});
	}

	@Test
	void multiplosDockedExibemAbasESeguemOrdem() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			layout(app, 1000, 700);
			TestController cA = new TestController();
			TestController cB = new TestController();
			app.addSidePanel(contributor("b", "Painel B", SidePanelMode.DOCKED, 20, cB), "p1", cB.getPanel());
			app.addSidePanel(contributor("a", "Painel A", SidePanelMode.DOCKED, 10, cA), "p1", cA.getPanel());
			app.openSidePanel("a");
			layout(app, 1000, 700);

			List<JToggleButton> tabs = findAll(app, JToggleButton.class);
			assertEquals(2, tabs.size());
			assertEquals("Painel A", tabs.get(0).getText());
			assertEquals("Painel B", tabs.get(1).getText());
			assertTrue(tabs.get(0).isSelected());
			assertFalse(tabs.get(1).isSelected());

			tabs.get(1).doClick();
			layout(app, 1000, 700);
			assertEquals("b", app.getActiveSidePanelId());
			assertEquals(2, findAll(app, JToggleButton.class).size());
			assertTrue(findAll(app, JToggleButton.class).get(1).isSelected());
		});
	}

	@Test
	void overlaySubstituiOutroOverlay() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			layout(app, 1000, 700);
			Rectangle before = app.getContentPanel().getBounds();
			app.addSidePanel(overlayContributor("o1", "Overlay 1"), "p1", new JPanel());
			app.addSidePanel(overlayContributor("o2", "Overlay 2"), "p2", new JPanel());

			app.openSidePanel("o1");
			layout(app, 1000, 700);
			assertEquals("o1", app.getActiveSidePanelId());

			app.openSidePanel("o2");
			layout(app, 1000, 700);
			assertEquals("o2", app.getActiveSidePanelId());
			assertEquals(1, app.getWorkspace().getOverlayLayer().getComponentCount());
			assertEquals(before, app.getContentPanel().getBounds());
		});
	}

	@Test
	void lifecycleEPersistenciaNoAppController() throws Exception {
		InMemorySettings settings = new InMemorySettings();
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			AppController controller = new AppController(app, null);
			controller.setAppServices(null, settings);
			TestController side = new TestController();
			controller.addSidePanel(contributor("persist", "Persist", SidePanelMode.DOCKED, 10, side),
					"plugin-a");

			controller.openSidePanel("persist");
			assertTrue(controller.isSidePanelOpen());
			assertEquals(1, side.initCount.get());
			assertEquals(1, side.changeCount.get());
			assertEquals("true", settings.get("system", "sidePanel.persist.open", ""));
			assertEquals("persist", settings.get("system", "sidePanel.active", ""));

			controller.collapseSidePanel();
			assertTrue(controller.isSidePanelCollapsed());
			assertEquals(1, side.hideCount.get());
			assertEquals("true", settings.get("system", "sidePanel.persist.collapsed", ""));

			controller.expandSidePanel();
			assertFalse(controller.isSidePanelCollapsed());
			assertEquals(2, side.changeCount.get());
			assertEquals(1, side.initCount.get());

			app.setSidePanelWidth("persist", 420);
			assertEquals("420", settings.get("system", "sidePanel.persist.width", ""));

			controller.closeSidePanel();
			assertFalse(controller.isSidePanelOpen());
			assertEquals(2, side.hideCount.get());
			assertEquals("false", settings.get("system", "sidePanel.persist.open", ""));
			assertEquals("", settings.get("system", "sidePanel.active", ""));

			controller.toggleSidePanel("persist");
			assertTrue(controller.isSidePanelOpen());
			assertEquals(3, side.changeCount.get());
		});
	}

	@Test
	void estadoPersistidoEhRestauradoSeContribuidorExistir() throws Exception {
		InMemorySettings settings = new InMemorySettings();
		settings.set("system", "sidePanel.restore.width", "420");
		settings.set("system", "sidePanel.restore.collapsed", "true");
		settings.set("system", "sidePanel.restore.open", "true");
		settings.set("system", "sidePanel.active", "restore");

		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			AppController controller = new AppController(app, null);
			controller.setAppServices(null, settings);
			TestController side = new TestController();
			controller.addSidePanel(contributor("restore", "Restore", SidePanelMode.DOCKED, 10, side),
					"plugin-a");

			assertTrue(controller.isSidePanelOpen());
			assertTrue(controller.isSidePanelCollapsed());
			assertEquals(420, app.getSidePanelWidth("restore"));
			assertEquals(0, side.initCount.get());

			controller.expandSidePanel();
			assertEquals(1, side.initCount.get());
			assertEquals(1, side.changeCount.get());
		});
	}

	@Test
	void restauracaoIgnoraPainelSemContribuidor() throws Exception {
		InMemorySettings settings = new InMemorySettings();
		settings.set("system", "sidePanel.sumiu.open", "true");
		settings.set("system", "sidePanel.active", "sumiu");

		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			AppController controller = new AppController(app, null);
			controller.setAppServices(null, settings);

			assertFalse(controller.isSidePanelOpen());
			assertNull(app.getActiveSidePanelId());
		});
	}

	@Test
	void removerPluginDescartaPainelControllerESemExcecao() throws Exception {
		InMemorySettings settings = new InMemorySettings();
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			layout(app, 1000, 700);
			AppController controller = new AppController(app, null);
			controller.setAppServices(null, settings);
			TestController side = new TestController();
			controller.addSidePanel(overlayContributor("remover", "Remover", side), "plugin-a");
			controller.openSidePanel("remover");
			layout(app, 1000, 700);
			assertTrue(app.getWorkspace().getOverlayLayer().isVisible());

			controller.removeMenuByPlugin("plugin-a");

			assertFalse(controller.isSidePanelOpen());
			assertFalse(app.hasSidePanel("remover"));
			assertNull(app.getActiveSidePanelId());
			assertFalse(app.getWorkspace().getOverlayLayer().isVisible());
			assertEquals(0, app.getWorkspace().getOverlayLayer().getComponentCount());
			assertEquals(1, side.hideCount.get());
			assertEquals(1, side.disposeCount.get());
			assertFalse(controller.isSidePanelOpen());
		});
	}

	@Test
	void telasCentraisContinuamFuncionandoComPainelAberto() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			layout(app, 1000, 700);
			app.addSidePanel(contributor("dock", "Dock", SidePanelMode.DOCKED), "plugin", new JPanel());
			app.openSidePanel("dock");
			layout(app, 1000, 700);

			JPanel central = new JPanel();
			app.showContent(central);
			layout(app, 1000, 700);
			assertEquals(1, app.getContentPanel().getComponentCount());
			assertTrue(app.getContentPanel().getComponent(0) instanceof javax.swing.JScrollPane);
			javax.swing.JScrollPane scroll = (javax.swing.JScrollPane) app.getContentPanel().getComponent(0);
			assertEquals(central, scroll.getViewport().getView());
			assertNotNull(app.getSidePanelSplitPane());
		});
	}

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

	private interface ThrowingRunnable {
		void run() throws Exception;
	}

	private static void layout(JPanelApp app, int width, int height) {
		app.setSize(width, height);
		layoutTree(app);
	}

	private static void layoutTree(Component component) {
		if (component instanceof Container container) {
			container.doLayout();
			for (Component child : container.getComponents()) {
				layoutTree(child);
			}
		}
	}

	private static void click(JLabel label) {
		label.dispatchEvent(new MouseEvent(label, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 4, 4, 1,
				false, MouseEvent.BUTTON1));
	}

	private static TestContributor contributor(String id, String title, SidePanelMode mode) {
		return new TestContributor(id, title, mode);
	}

	private static TestContributor overlayContributor(String id, String title) {
		return new TestContributor(id, title, SidePanelMode.OVERLAY);
	}

	private static TestContributor contributor(String id, String title, SidePanelMode mode, int order,
			TestController controller) {
		TestContributor contributor = new TestContributor(id, title, mode);
		contributor.order = order;
		contributor.controller = controller;
		return contributor;
	}

	private static TestContributor overlayContributor(String id, String title, TestController controller) {
		TestContributor contributor = new TestContributor(id, title, SidePanelMode.OVERLAY);
		contributor.controller = controller;
		return contributor;
	}

	private static JButton findButtonByTooltip(Container root, String tooltip) {
		for (JButton button : findAll(root, JButton.class)) {
			if (tooltip.equals(button.getToolTipText())) {
				return button;
			}
		}
		return null;
	}

	private static JLabel findLabelByTooltip(Container root, String tooltip) {
		for (JLabel label : findAll(root, JLabel.class)) {
			if (tooltip.equals(label.getToolTipText())) {
				return label;
			}
		}
		return null;
	}

	private static <T extends Component> List<T> findAll(Container root, Class<T> type) {
		List<T> found = new ArrayList<>();
		for (Component component : root.getComponents()) {
			if (type.isInstance(component)) {
				found.add(type.cast(component));
			}
			if (component instanceof Container container) {
				found.addAll(findAll(container, type));
			}
		}
		return found;
	}


	@Test
	void criacaoDoPainelEhLazyEOverlayEhDescartadoAoFechar() throws Exception {
		InMemorySettings settings = new InMemorySettings();
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			AppController controller = new AppController(app, null);
			controller.setAppServices(null, settings);
			AtomicInteger created = new AtomicInteger();
			AtomicInteger disposed = new AtomicInteger();
			SidePanelContributor contributor = new SidePanelContributor() {
				@Override
				public String id() {
					return "overlay-lazy";
				}

				@Override
				public String title() {
					return "Overlay Lazy";
				}

				@Override
				public SidePanelMode mode() {
					return SidePanelMode.OVERLAY;
				}

				@Override
				public com.dsg.nexusmod.controller.ControllerContent<? extends JPanel> createController() {
					created.incrementAndGet();
					return new TestController() {
						@Override
						public void onDispose() {
							super.onDispose();
							disposed.incrementAndGet();
						}
					};
				}
			};

			controller.addSidePanel(contributor, "plugin-a");
			assertEquals(0, created.get(), "createController deve ser postergado até a primeira abertura");

			controller.openSidePanel("overlay-lazy");
			assertEquals(1, created.get());

			controller.closeSidePanel();
			assertEquals(1, disposed.get(), "OVERLAY deve ser descartado ao fechar");

			controller.openSidePanel("overlay-lazy");
			assertEquals(2, created.get());
		});
	}

	@Test
	void eventoPluginUnloadedRemovePainelSemTelaDeConfiguracoes() throws Exception {
		InMemorySettings settings = new InMemorySettings();
		AtomicReference<JPanelApp> appRef = new AtomicReference<>();
		onEdt(() -> {
			HostEventBus bus = new HostEventBus();
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			appRef.set(app);
			AppController controller = new AppController(app, null, bus);
			controller.setAppServices(null, settings);
			controller.addSidePanel(overlayContributor("p-unload", "P Unload"), "plugin-a");
			assertTrue(app.hasSidePanel("p-unload"));
			bus.publish(new com.dsg.nexusmod.events.PluginUnloaded("plugin-a"));
		});
		SwingUtilities.invokeAndWait(() -> {
		});
		assertFalse(appRef.get().hasSidePanel("p-unload"));
	}

	private static class TestContributor implements SidePanelContributor {
		private final String id;
		private final String title;
		private final SidePanelMode mode;
		int order = 100;
		TestController controller = new TestController();

		TestContributor(String id, String title, SidePanelMode mode) {
			this.id = id;
			this.title = title;
			this.mode = mode;
		}

		@Override
		public String id() {
			return id;
		}

		@Override
		public String title() {
			return title;
		}

		@Override
		public javax.swing.Icon icon() {
			return AppIcons.get(AppIcon.FILE, 16);
		}

		@Override
		public SidePanelMode mode() {
			return mode;
		}

		@Override
		public int order() {
			return order;
		}

		@Override
		public com.dsg.nexusmod.controller.ControllerContent<? extends JPanel> createController() {
			return controller;
		}
	}

	private static class TestController implements com.dsg.nexusmod.controller.ControllerContent<JPanel>,
			OnInit, OnChange, OnHide, OnDispose {
		private final JPanel panel = new JPanel();
		final AtomicInteger initCount = new AtomicInteger();
		final AtomicInteger changeCount = new AtomicInteger();
		final AtomicInteger hideCount = new AtomicInteger();
		final AtomicInteger disposeCount = new AtomicInteger();

		@Override
		public JPanel getPanel() {
			return panel;
		}

		@Override
		public void onInit(ControllerRoot contextApp) {
			initCount.incrementAndGet();
		}

		@Override
		public void onChage(ControllerRoot contextApp) {
			changeCount.incrementAndGet();
		}

		@Override
		public void onHide() {
			hideCount.incrementAndGet();
		}

		@Override
		public void onDispose() {
			disposeCount.incrementAndGet();
		}
	}

	private static class InMemorySettings implements SettingsService {
		private final Map<String, Map<String, String>> data = new LinkedHashMap<>();

		@Override
		public String get(String pluginId, String key, String defaultValue) {
			Map<String, String> values = data.get(pluginId);
			if (values == null) {
				return defaultValue;
			}
			String value = values.get(key);
			return value == null ? defaultValue : value;
		}

		@Override
		public void set(String pluginId, String key, String value) {
			data.computeIfAbsent(pluginId, k -> new LinkedHashMap<>()).put(key, value);
		}

		@Override
		public Map<String, String> getAll(String pluginId) {
			return new LinkedHashMap<>(data.getOrDefault(pluginId, Map.of()));
		}

		@Override
		public void register(SettingsContributor contributor) {
		}

		@Override
		public List<SettingsContributor> getContributors() {
			return List.of();
		}
	}
}
