package com.dsg.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.ui.SidePanelDefinition;
import com.dsg.nexusmod.ui.SidePanelMode;
import com.formdev.flatlaf.FlatDarculaLaf;

class SidePanelTest {

	@Test
	void dockedEncolheERestauraConteudo() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			layout(app, 1000, 700);
			Rectangle before = app.getContentPanel().getBounds();
			app.addSidePanel(panel("dock", "Dock", SidePanelMode.DOCKED), "plugin", new JPanel());
			app.openSidePanel("dock");
			layout(app, 1000, 700);
			assertTrue(app.isSidePanelOpen());
			assertTrue(app.getContentPanel().getWidth() < before.width);
			app.closeSidePanel();
			layout(app, 1000, 700);
			assertNull(app.getSidePanelSplitPane());
			assertEquals(before, app.getContentPanel().getBounds());
		});
	}

	@Test
	void overlayNaoAlteraBoundsDoConteudo() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			layout(app, 1000, 700);
			Rectangle before = app.getContentPanel().getBounds();
			app.addSidePanel(panel("over", "Overlay", SidePanelMode.OVERLAY), "plugin", new JPanel());
			app.openSidePanel("over");
			layout(app, 1000, 700);
			assertEquals(before, app.getContentPanel().getBounds());
			assertTrue(app.getWorkspace().getOverlayLayer().isVisible());
			app.closeSidePanel();
			layout(app, 1000, 700);
			assertFalse(app.getWorkspace().getOverlayLayer().isVisible());
		});
	}

	@Test
	void colapsoViraFaixaEExpandirVoltaAoDock() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			layout(app, 1000, 700);
			int initialWidth = app.getContentPanel().getWidth();
			app.addSidePanel(panel("dock", "Dock", SidePanelMode.DOCKED), "plugin", new JPanel());
			app.openSidePanel("dock");
			layout(app, 1000, 700);
			app.collapseSidePanel();
			layout(app, 1000, 700);
			assertTrue(app.isSidePanelCollapsed());
			assertEquals(initialWidth - 36, app.getContentPanel().getWidth());
			JLabel strip = findLabelByTooltip(app, "Dock");
			assertNotNull(strip);
			click(strip);
			layout(app, 1000, 700);
			assertFalse(app.isSidePanelCollapsed());
		});
	}

	@Test
	void larguraRespeitaMinimoMaximo() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			layout(app, 1000, 700);
			SidePanelDefinition limited = SidePanelDefinition.builder()
					.id("limitado").title("Limitado").mode(SidePanelMode.DOCKED)
					.preferredWidth(300).minWidth(220).maxWidth(420).build();
			app.addSidePanel(limited, "plugin", new JPanel());
			app.openSidePanel("limitado");
			layout(app, 1000, 700);
			JSplitPane split = app.getSidePanelSplitPane();
			assertNotNull(split);
			assertEquals(300, app.getSidePanelWidth("limitado"));
		});
	}

	@Test
	void controllerRecebeLifecycleAnnotations() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			AppController root = new AppController(app, null);
			JPanel content = new JPanel();
			TrackedController controller = new TrackedController(content);
			SidePanelDefinition def = SidePanelDefinition.builder()
					.id("life").title("Life").factory(() -> controller).build();
			root.addSidePanel(def, "plugin");
			root.openSidePanel("life");
			layout(app, 1000, 700);
			assertEquals(1, controller.init);
			assertEquals(1, controller.change);
			root.closeSidePanel();
			layout(app, 1000, 700);
			assertEquals(1, controller.hide);
		});
	}

	@Test
	void dockedSobreviveANavegacaoEPersisteAteUnload() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			AppController root = new AppController(app, null);
			AtomicReference<TrackedController> current = new AtomicReference<>();
			java.util.concurrent.atomic.AtomicInteger created = new java.util.concurrent.atomic.AtomicInteger();
			root.addSidePanel(SidePanelDefinition.builder()
					.id("dock-nav").title("Dock").mode(SidePanelMode.DOCKED)
					.factory(() -> {
						TrackedController controller = new TrackedController(new JPanel());
						created.incrementAndGet();
						current.set(controller);
						return controller;
					}).build(), "plugin");
			root.openSidePanel("dock-nav");
			layout(app, 1000, 700);
			assertEquals(1, created.get());
			TrackedController first = current.get();
			assertEquals(1, first.init);

			root.showContent(new JPanel());
			layout(app, 1000, 700);
			assertTrue(root.isSidePanelOpen());
			assertEquals("dock-nav", app.getActiveSidePanelId());
			assertSame(first, current.get());
			assertEquals(1, created.get());
			assertEquals(0, first.dispose);

			root.closeSidePanel();
			layout(app, 1000, 700);
			assertEquals(1, first.hide);
			assertEquals(0, first.dispose);

			root.openSidePanel("dock-nav");
			layout(app, 1000, 700);
			assertEquals(1, created.get());
			assertSame(first, current.get());

			root.removeMenuByPlugin("plugin");
			assertEquals(1, first.dispose);
			assertFalse(app.hasSidePanel("dock-nav"));
		});
	}

	@Test
	void overlayEDescartadoAoFecharEReabertoCriaNovoController() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			AppController root = new AppController(app, null);
			AtomicReference<TrackedController> current = new AtomicReference<>();
			java.util.concurrent.atomic.AtomicInteger created = new java.util.concurrent.atomic.AtomicInteger();
			root.addSidePanel(SidePanelDefinition.builder()
					.id("overlay-close").title("Overlay").mode(SidePanelMode.OVERLAY)
					.factory(() -> {
						TrackedController controller = new TrackedController(new JPanel());
						created.incrementAndGet();
						current.set(controller);
						return controller;
					}).build(), "plugin");
			root.openSidePanel("overlay-close");
			layout(app, 1000, 700);
			assertEquals(1, created.get());
			TrackedController first = current.get();

			root.closeSidePanel();
			layout(app, 1000, 700);
			assertEquals(1, first.hide);
			assertEquals(1, first.dispose);

			root.openSidePanel("overlay-close");
			layout(app, 1000, 700);
			assertEquals(2, created.get());
			assertTrue(current.get() != first);
			TrackedController second = current.get();

			root.removeMenuByPlugin("plugin");
			assertEquals(1, second.dispose);
			assertFalse(app.hasSidePanel("overlay-close"));
		});
	}

	@Test
	void ambosOsPaineisSaoDescartadosNoUnload() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			AppController root = new AppController(app, null);
			TrackedController dock = new TrackedController(new JPanel());
			TrackedController overlay = new TrackedController(new JPanel());
			root.addSidePanel(SidePanelDefinition.builder()
					.id("dock-unload").title("Dock").mode(SidePanelMode.DOCKED)
					.factory(() -> dock).build(), "plugin");
			root.addSidePanel(SidePanelDefinition.builder()
					.id("overlay-unload").title("Overlay").mode(SidePanelMode.OVERLAY)
					.factory(() -> overlay).build(), "plugin");
			root.openSidePanel("dock-unload");
			layout(app, 1000, 700);
			assertEquals(1, dock.init);
			assertEquals(0, dock.dispose);

			root.openSidePanel("overlay-unload");
			layout(app, 1000, 700);
			assertEquals(1, overlay.init);
			assertEquals(0, overlay.dispose);

			root.removeMenuByPlugin("plugin");
			assertEquals(1, dock.dispose);
			assertEquals(1, overlay.dispose);
			assertFalse(app.hasSidePanel("dock-unload"));
			assertFalse(app.hasSidePanel("overlay-unload"));
		});
	}

	public static class TrackedController {
		private final JPanel panel;
		int init;
		int change;
		int hide;
		int dispose;

		public TrackedController(JPanel panel) {
			this.panel = panel;
		}

		public JPanel getPanel() {
			return panel;
		}

		@com.dsg.nexusmod.ui.lifecycle.OnInit
		void init(UiHost host) {
			init++;
		}

		@com.dsg.nexusmod.ui.lifecycle.OnChange
		void change(UiHost host) {
			change++;
		}

		@com.dsg.nexusmod.ui.lifecycle.OnHide
		void hide() {
			hide++;
		}

		@com.dsg.nexusmod.ui.lifecycle.OnDispose
		void dispose() {
			dispose++;
		}
	}

	private static SidePanelDefinition panel(String id, String title, SidePanelMode mode) {
		return SidePanelDefinition.builder().id(id).title(title).mode(mode).build();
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

	private static void layout(JPanelApp app, int w, int h) {
		app.setSize(w, h);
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
}
