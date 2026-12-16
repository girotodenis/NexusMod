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

/**
 * Testes de integração do ciclo de vida dos controllers do aplicativo.
 * <p>
 * Valida que a criação de componentes Swing e a execução dos hooks de ciclo de
 * vida ({@code OnInit}, {@code OnHide}, {@code OnDispose}) ocorrem sempre na EDT
 * (Event Dispatch Thread), mesmo quando as operações são disparadas de outra
 * thread. Também verifica que listeners registrados no {@link EventBus} e
 * listeners Swing são removidos ao esconder, descarregar (unload) ou fechar
 * telas e painéis laterais, evitando vazamentos.
 */
class ControllerLifecycleEdtTest {


	/**
	 * Verifica que criação e descarte de uma tela ocorrem na EDT.
	 * <p>
	 * Cenário: uma tela registrada por {@code ScreenDefinition} cujo factory cria
	 * um controller que marca se cada hook rodou na EDT e assina um evento no
	 * barramento. Ação: abre a tela, depois troca o conteúdo principal por um novo
	 * painel. Resultado esperado: factory, criação do {@link JPanel},
	 * {@code OnInit}, {@code OnHide} e {@code OnDispose} executam na EDT, e as
	 * assinaturas do barramento voltam ao valor inicial após o descarte.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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

	/**
	 * Verifica que conteúdo sem {@code ScreenDefinition} também é descartado ao
	 * esconder.
	 * <p>
	 * Cenário: um controller é exibido diretamente via {@code showContent}. Ação:
	 * substitui-se o conteúdo por um novo painel. Resultado esperado:
	 * {@code OnInit} ocorre uma única vez na EDT e, ao esconder, {@code OnDispose}
	 * também ocorre uma vez na EDT.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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

	/**
	 * Verifica o descarte de painel lateral em modo overlay.
	 * <p>
	 * Cenário: um painel lateral overlay é registrado e aberto. Ação: fecha-se o
	 * painel lateral. Resultado esperado: {@code OnInit} e a criação do painel
	 * ocorrem na EDT, assinaturas são adicionadas ao abrir, {@code OnDispose} roda
	 * na EDT ao fechar e as assinaturas retornam ao patamar anterior.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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

	/**
	 * Verifica que o unload de um plugin remove listeners do barramento e do
	 * Swing.
	 * <p>
	 * Cenário: um menu de plugin é adicionado e aberto, criando um controller. Ação:
	 * o menu do plugin é removido por {@code removeMenuByPlugin}. Resultado
	 * esperado: o número de assinaturas do {@link EventBus} e de listeners Swing
	 * retorna ao baseline, sem vazamentos.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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

	/**
	 * Verifica que o evento {@link PluginUnloaded} remove menus e painéis do plugin.
	 * <p>
	 * Cenário: são registrados um painel docked e uma tela associados ao mesmo
	 * plugin, e ambos são abertos. Ação: publica-se um evento
	 * {@link PluginUnloaded} para o plugin. Resultado esperado: o painel lateral
	 * deixa de existir no aplicativo e as assinaturas do barramento voltam ao
	 * baseline.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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

	/**
	 * Verifica que recarregar o menu e chamar {@code updateAll} não acumulam
	 * assinaturas.
	 * <p>
	 * Cenário: um item de menu é adicionado para um plugin. Ação: executa-se
	 * {@code loadMenu} repetidas vezes, remove-se o menu, adiciona-se outro item e
	 * executa-se {@code updateAll} intercalado com {@code loadMenu}. Resultado
	 * esperado: recarregar o menu mantém a quantidade de assinaturas estável e,
	 * após remover o menu, o total volta ao baseline, sem assinaturas antigas do
	 * {@code CustomSideMenu}.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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

	/**
	 * Controller de teste que registra em qual thread cada etapa do ciclo de vida
	 * foi executada.
	 * <p>
	 * Cada hook marca uma flag booleana indicando se rodou na EDT e incrementa um
	 * contador. Ao iniciar, assina um evento no barramento; ao descartar, cancela
	 * a assinatura, permitindo que os testes verifiquem remoção de listeners.
	 */
	static class EdtTrackedController implements ControllerContent<JPanel> {
		/** Indica se {@code OnInit} executou na EDT. */
		final AtomicBoolean initOnEdt = new AtomicBoolean();
		/** Indica se {@code OnHide} executou na EDT. */
		final AtomicBoolean hideOnEdt = new AtomicBoolean();
		/** Indica se {@code OnDispose} executou na EDT. */
		final AtomicBoolean disposeOnEdt = new AtomicBoolean();
		/** Indica se a criação do painel executou na EDT. */
		final AtomicBoolean panelOnEdt = new AtomicBoolean();
		/** Contador de execuções de {@code OnInit}. */
		final AtomicInteger inits = new AtomicInteger();
		/** Contador de execuções de {@code OnHide}. */
		final AtomicInteger hides = new AtomicInteger();
		/** Contador de execuções de {@code OnDispose}. */
		final AtomicInteger disposes = new AtomicInteger();
		/** Barramento usado para assinar eventos no início do ciclo de vida. */
		private final EventBus events;
		/** Assinatura ativa criada em {@code OnInit}, se houver barramento. */
		private Subscription subscription;
		/** Painel criado sob demanda em {@link #getPanel()}. */
		private JPanel panel;

		/**
		 * Cria o controller de teste.
		 * @param events barramento de eventos opcional para assinaturas de teste
		 */
		EdtTrackedController(EventBus events) {
			this.events = events;
		}

		/**
		 * Hook de inicialização: contabiliza a chamada, registra se rodou na EDT e
		 * assina {@link OpenSettingsRequested} quando há barramento configurado.
		 */
		@OnInit
		void onInit() {
			inits.incrementAndGet();
			initOnEdt.set(SwingUtilities.isEventDispatchThread());
			if (events != null) {
				subscription = events.subscribe(OpenSettingsRequested.class, event -> {
				});
			}
		}

		/**
		 * Hook de ocultação: contabiliza a chamada e registra se rodou na EDT.
		 */
		@OnHide
		void onHide() {
			hides.incrementAndGet();
			hideOnEdt.set(SwingUtilities.isEventDispatchThread());
		}

		/**
		 * Hook de descarte: contabiliza a chamada, registra se rodou na EDT e cancela
		 * a assinatura do barramento, se existente.
		 */
		@OnDispose
		void onDispose() {
			disposes.incrementAndGet();
			disposeOnEdt.set(SwingUtilities.isEventDispatchThread());
			if (subscription != null) {
				subscription.unsubscribe();
				subscription = null;
			}
		}

		/**
		 * Retorna o painel do controller, criando-o uma única vez e registrando se a
		 * criação ocorreu na EDT.
		 * @return painel {@link JPanel} do controller
		 */
		@Override
		public JPanel getPanel() {
			if (panel == null) {
				panel = new JPanel();
				panelOnEdt.set(SwingUtilities.isEventDispatchThread());
			}
			return panel;
		}
	}

	/**
	 * Executa um trecho de código na EDT e propaga falhas ocorridas lá.
	 * <p>
	 * Utiliza {@link SwingUtilities#invokeAndWait(Runnable)} para garantir a
	 * execução em thread correta e repassa {@link AssertionError} diretamente,
	 * embrulhando outras exceções em {@link AssertionError}.
	 * @param runnable trecho de código a executar na EDT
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
	 * Abstração funcional para trechos de código que podem lançar exceções
	 * verificadas, usada por {@link #onEdt(ThrowingRunnable)}.
	 */
	private interface ThrowingRunnable {
		/**
		 * Executa o trecho de código.
		 * @throws Exception se ocorrer erro durante a execução
		 */
		void run() throws Exception;
	}
}
