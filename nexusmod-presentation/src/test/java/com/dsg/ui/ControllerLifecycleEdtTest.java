package com.dsg.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.nexusmod.events.PluginUnloaded;
import com.dsg.nexusmod.events.Subscription;
import com.dsg.nexusmod.ui.ScreenDefinition;
import com.dsg.nexusmod.ui.SidePanelDefinition;
import com.dsg.nexusmod.ui.SidePanelMode;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnHide;
import com.dsg.nexusmod.ui.lifecycle.OnInit;
import com.formdev.flatlaf.FlatDarculaLaf;

class ControllerLifecycleEdtTest {

	@Test
	void criacaoEDisposeDeTelaEOcorremNaEdtMesmoChamandoDeOutraThread() throws Exception {
		HostEventBus bus = new HostEventBus();
		AtomicReference<JPanelApp> panelRef = new AtomicReference<>();
		AtomicReference<AppController> rootRef = new AtomicReference<>();
		onEdt(() -> {
			JPanelApp panel = new JPanelApp(FlatDarculaLaf.class);
			panelRef.set(panel);
			rootRef.set(new AppController(panel, null, bus));
		});
		AppController root = rootRef.get();
		EdtTrackedController controller = new EdtTrackedController(bus);
		AtomicBoolean factoryOnEdt = new AtomicBoolean();
		ScreenDefinition screen = ScreenDefinition.builder()
				.id("edt.screen")
				.title("EDT")
				.factory(() -> {
					factoryOnEdt.set(SwingUtilities.isEventDispatchThread());
					return controller;
				})
				.build();
		root.addMenuItem(screen, "plugin-edt");
		int baseline = ListenerProbe.eventBusSubscriptions(bus);

		root.openScreen(screen);
		assertTrue(factoryOnEdt.get(), "factory da tela deveria rodar na EDT");
		assertTrue(controller.initOnEdt.get(), "OnInit deveria rodar na EDT");
		assertTrue(controller.panelOnEdt.get(), "criação do JPanel deveria ocorrer na EDT");

		root.showContent(new JPanel());
		assertTrue(controller.hideOnEdt.get(), "OnHide deveria rodar na EDT");
		assertTrue(controller.disposeOnEdt.get(), "OnDispose deveria rodar na EDT");
		assertEquals(baseline, ListenerProbe.eventBusSubscriptions(bus),
				"listener da tela deveria ser removido no dispose");
	}

	@Test
	void conteudoSemScreenDefinitionTambemEDescartadoAoEsconder() throws Exception {
		HostEventBus bus = new HostEventBus();
		AtomicReference<JPanelApp> panelRef = new AtomicReference<>();
		AtomicReference<AppController> rootRef = new AtomicReference<>();
		onEdt(() -> {
			JPanelApp panel = new JPanelApp(FlatDarculaLaf.class);
			panelRef.set(panel);
			rootRef.set(new AppController(panel, null, bus));
		});
		AppController root = rootRef.get();
		EdtTrackedController first = new EdtTrackedController(bus);
		root.showContent(first);
		assertTrue(first.initOnEdt.get());
		assertEquals(1, first.inits.get());

		root.showContent(new JPanel());
		assertTrue(first.disposeOnEdt.get());
		assertEquals(1, first.disposes.get());
	}

	@Test
	void painelOverlayEDisposeNaEdtEListenerRemovido() throws Exception {
		HostEventBus bus = new HostEventBus();
		AtomicReference<JPanelApp> panelRef = new AtomicReference<>();
		AtomicReference<AppController> rootRef = new AtomicReference<>();
		onEdt(() -> {
			JPanelApp panel = new JPanelApp(FlatDarculaLaf.class);
			panelRef.set(panel);
			rootRef.set(new AppController(panel, null, bus));
		});
		AppController root = rootRef.get();
		int baseline = ListenerProbe.eventBusSubscriptions(bus);
		EdtTrackedController controller = new EdtTrackedController(bus);
		SidePanelDefinition panel = SidePanelDefinition.builder()
				.id("edt.overlay")
				.title("Overlay")
				.mode(SidePanelMode.OVERLAY)
				.factory(() -> controller)
				.build();
		root.addSidePanel(panel, "plugin-edt");
		root.openSidePanel("edt.overlay");
		assertTrue(controller.initOnEdt.get());
		assertTrue(controller.panelOnEdt.get());
		assertTrue(ListenerProbe.eventBusSubscriptions(bus) > baseline);

		root.closeSidePanel();
		assertTrue(controller.disposeOnEdt.get());
		assertEquals(baseline, ListenerProbe.eventBusSubscriptions(bus),
				"listener do painel deveria ser removido no dispose do overlay");
	}

	@Test
	void unloadRemoveListenersDoEventBusEContadoresDeSwing() throws Exception {
		HostEventBus bus = new HostEventBus();
		AtomicReference<JPanelApp> panelRef = new AtomicReference<>();
		AtomicReference<AppController> rootRef = new AtomicReference<>();
		onEdt(() -> {
			JPanelApp panel = new JPanelApp(FlatDarculaLaf.class);
			panelRef.set(panel);
			rootRef.set(new AppController(panel, null, bus));
		});
		JPanelApp panel = panelRef.get();
		AppController root = rootRef.get();
		int baselineListeners = ListenerProbe.eventBusSubscriptions(bus);
		int baselineSwing = ListenerProbe.swingListeners(panel);

		AtomicBoolean factory = new AtomicBoolean();
		ScreenDefinition screen = ScreenDefinition.builder()
				.id("unload.screen")
				.title("Unload")
				.factory(() -> {
					factory.set(true);
					return new EdtTrackedController(bus);
				})
				.build();
		root.addMenuItem(screen, "plugin-unload");
		onEdt(panel::loadMenu);
		root.openScreen(screen);
		assertTrue(factory.get());
		onEdt(panel::loadMenu);

		root.removeMenuByPlugin("plugin-unload");
		onEdt(() -> {
		});
		assertEquals(baselineListeners, ListenerProbe.eventBusSubscriptions(bus));
		assertEquals(baselineSwing, ListenerProbe.swingListeners(panel));
	}

	@Test
	void eventoPluginUnloadedRemoveMenusEPaineisDoPlugin() throws Exception {
		HostEventBus bus = new HostEventBus();
		AtomicReference<JPanelApp> panelRef = new AtomicReference<>();
		AtomicReference<AppController> rootRef = new AtomicReference<>();
		onEdt(() -> {
			JPanelApp panel = new JPanelApp(FlatDarculaLaf.class);
			panelRef.set(panel);
			rootRef.set(new AppController(panel, null, bus));
		});
		JPanelApp panel = panelRef.get();
		AppController root = rootRef.get();
		int baseline = ListenerProbe.eventBusSubscriptions(bus);

		root.addSidePanel(SidePanelDefinition.builder()
				.id("unload.dock").title("Dock").mode(SidePanelMode.DOCKED)
				.factory(() -> new EdtTrackedController(bus)).build(), "plugin-unload");
		root.openSidePanel("unload.dock");
		ScreenDefinition screen = ScreenDefinition.builder()
				.id("unload.screen2").title("Screen")
				.factory(() -> new EdtTrackedController(bus)).build();
		root.addMenuItem(screen, "plugin-unload");
		onEdt(panel::loadMenu);
		root.openScreen(screen);
		onEdt(() -> {
		});

		bus.publish(new PluginUnloaded("plugin-unload"));
		onEdt(() -> {
		});
		assertFalse(panel.hasSidePanel("unload.dock"));
		assertEquals(baseline, ListenerProbe.eventBusSubscriptions(bus));
	}

	@Test
	void loadMenuEUpdateAllNaoAcumulamListeners() throws Exception {
		HostEventBus bus = new HostEventBus();
		AtomicReference<JPanelApp> panelRef = new AtomicReference<>();
		onEdt(() -> {
			JPanelApp panel = new JPanelApp(FlatDarculaLaf.class);
			panel.setEventBus(bus);
			panelRef.set(panel);
		});
		JPanelApp panel = panelRef.get();
		int baseline = ListenerProbe.eventBusSubscriptions(bus);
		panel.addMenuItem("Do Plugin", null, item -> {
		}, 1, "plugin-menu");
		onEdt(panel::loadMenu);
		int withItem = ListenerProbe.eventBusSubscriptions(bus);
		assertTrue(withItem > baseline);

		onEdt(panel::loadMenu);
		onEdt(panel::loadMenu);
		assertEquals(withItem, ListenerProbe.eventBusSubscriptions(bus),
				"recarregar o menu não deve duplicar assinaturas");

		panel.removeMenuByPlugin("plugin-menu");
		assertEquals(baseline, ListenerProbe.eventBusSubscriptions(bus));

		panel.addMenuItem("Outro Plugin", null, item -> {
		}, 1, "plugin-menu");
		onEdt(panel::loadMenu);
		onEdt(() -> panel.updateAll(FlatDarculaLaf.class));
		onEdt(panel::loadMenu);
		panel.removeMenuByPlugin("plugin-menu");
		assertEquals(baseline, ListenerProbe.eventBusSubscriptions(bus),
				"updateAll/rebuild não deve deixar assinaturas antigas do CustomSideMenu");
	}

	static class EdtTrackedController implements ControllerContent<JPanel> {
		final AtomicBoolean initOnEdt = new AtomicBoolean();
		final AtomicBoolean hideOnEdt = new AtomicBoolean();
		final AtomicBoolean disposeOnEdt = new AtomicBoolean();
		final AtomicBoolean panelOnEdt = new AtomicBoolean();
		final AtomicInteger inits = new AtomicInteger();
		final AtomicInteger hides = new AtomicInteger();
		final AtomicInteger disposes = new AtomicInteger();
		private final EventBus events;
		private Subscription subscription;
		private JPanel panel;

		EdtTrackedController(EventBus events) {
			this.events = events;
		}

		@OnInit
		void onInit() {
			inits.incrementAndGet();
			initOnEdt.set(SwingUtilities.isEventDispatchThread());
			if (events != null) {
				subscription = events.subscribe(OpenSettingsRequested.class, event -> {
				});
			}
		}

		@OnHide
		void onHide() {
			hides.incrementAndGet();
			hideOnEdt.set(SwingUtilities.isEventDispatchThread());
		}

		@OnDispose
		void onDispose() {
			disposes.incrementAndGet();
			disposeOnEdt.set(SwingUtilities.isEventDispatchThread());
			if (subscription != null) {
				subscription.unsubscribe();
				subscription = null;
			}
		}

		@Override
		public JPanel getPanel() {
			if (panel == null) {
				panel = new JPanel();
				panelOnEdt.set(SwingUtilities.isEventDispatchThread());
			}
			return panel;
		}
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
}
