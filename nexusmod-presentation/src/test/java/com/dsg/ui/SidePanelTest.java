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

/**
 * Testes de interface do suporte a painéis laterais do {@link JPanelApp}.
 * <p>
 * Valida os dois modos de exibição ({@link SidePanelMode#DOCKED} e
 * {@link SidePanelMode#OVERLAY}), o colapso em faixa, os limites de largura, o
 * acionamento dos hooks de ciclo de vida dos controllers, a persistência de
 * painéis docked durante a navegação e o descarte correto de painéis no unload
 * do plugin. Todos os cenários executam na EDT com layout manual dos
 * componentes.
 */
class SidePanelTest {


	/**
	 * Verifica que um painel docked encolhe o conteúdo e o restaura ao fechar.
	 * <p>
	 * Cenário: aplicativo com layout 1000x700 e painel docked registrado. Ação:
	 * abre e fecha o painel, reaplicando o layout. Resultado esperado: ao abrir, o
	 * painel fica aberto e o conteúdo perde largura; ao fechar, o
	 * {@code splitPane} é removido e os bounds do conteúdo voltam ao valor
	 * original.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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

	/**
	 * Verifica que um painel overlay não altera os bounds do conteúdo.
	 * <p>
	 * Cenário: painel overlay registrado e aberto sobre o conteúdo. Ação: mede-se
	 * os bounds do conteúdo e a visibilidade da camada de overlay antes e depois.
	 * Resultado esperado: os bounds do conteúdo permanecem iguais, a camada de
	 * overlay fica visível ao abrir e invisível ao fechar.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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

	/**
	 * Verifica o colapso do painel docked em faixa e sua reexpansão por clique.
	 * <p>
	 * Cenário: painel docked aberto. Ação: chama {@code collapseSidePanel()},
	 * verifica a faixa estreita e simula clique no label com tooltip do painel.
	 * Resultado esperado: no colapso o painel fica marcado como colapsado e o
	 * conteúdo ocupa a largura original menos 36 pixels; o clique reexpande o
	 * painel.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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

	/**
	 * Verifica a aplicação da largura preferida dentro dos limites permitidos.
	 * <p>
	 * Cenário: painel docked com largura preferida 300, mínima 220 e máxima 420.
	 * Ação: abre o painel e consulta o split pane e a largura ativa. Resultado
	 * esperado: o split pane existe e a largura ativa é 300.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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

	/**
	 * Verifica que o controller do painel recebe os hooks de ciclo de vida.
	 * <p>
	 * Cenário: painel lateral cujo factory retorna um controller rastreado. Ação:
	 * abre e fecha o painel via {@link AppController}. Resultado esperado:
	 * {@code OnInit} e {@code OnChange} executam uma vez na abertura e
	 * {@code OnHide} executa uma vez no fechamento.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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

	/**
	 * Verifica que um painel docked persiste durante a navegação até o unload.
	 * <p>
	 * Cenário: painel docked aberto pelo controller root. Ação: troca-se o
	 * conteúdo principal, fecha-se o painel, reabre-se e remove-se o menu do
	 * plugin. Resultado esperado: a navegação não recria nem descarta o controller
	 * (permanece o mesmo); fechar apenas chama {@code OnHide}; reabrir reutiliza o
	 * mesmo controller; o unload chama {@code OnDispose} e remove o painel do
	 * aplicativo.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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

	/**
	 * Verifica que um painel overlay é descartado ao fechar e recriado ao reabrir.
	 * <p>
	 * Cenário: painel overlay aberto pelo controller root. Ação: fecha, reabre e
	 * remove o menu do plugin. Resultado esperado: fechar chama {@code OnHide} e
	 * {@code OnDispose}; reabrir cria um novo controller (contador 2 e instância
	 * diferente); o unload descarta o segundo controller e remove o painel.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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

	/**
	 * Verifica que painéis docked e overlay são descartados no unload.
	 * <p>
	 * Cenário: painel docked e painel overlay do mesmo plugin são abertos. Ação:
	 * remove-se o menu do plugin. Resultado esperado: ambos os controllers recebem
	 * {@code OnDispose}, e os dois painéis deixam de existir no aplicativo.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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

	/**
	 * Verifica que o puxador da borda esquerda redimensiona um painel overlay e
	 * notifica a nova largura.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void overlayPodeSerRedimensionadoPeloUsuario() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			layout(app, 1400, 700);
			AtomicReference<Integer> notified = new AtomicReference<>();
			app.setSidePanelListener(new JPanelApp.SidePanelListener() {
				/**
				 * Captura a largura notificada.
				 * @param id identificador do painel
				 * @param width nova largura
				 */
				@Override
				public void onSidePanelWidthChanged(String id, int width) {
					notified.set(width);
				}
			});
			app.addSidePanel(SidePanelDefinition.builder()
					.id("over-resize").title("Overlay").mode(SidePanelMode.OVERLAY)
					.preferredWidth(400).minWidth(200).maxWidth(800).build(), "plugin", new JPanel());
			app.openSidePanel("over-resize");
			layout(app, 1400, 700);

			JPanel handle = (JPanel) findComponentByName(
					app.getWorkspace().getOverlayLayer(), "sidePanelResizeHandle");
			assertNotNull(handle);
			handle.dispatchEvent(mouseAt(handle, MouseEvent.MOUSE_PRESSED, 1000));
			handle.dispatchEvent(mouseAt(handle, MouseEvent.MOUSE_DRAGGED, 800));
			handle.dispatchEvent(mouseAt(handle, MouseEvent.MOUSE_RELEASED, 800));
			layout(app, 1400, 700);

			assertEquals(600, app.getSidePanelWidth("over-resize"));
			assertEquals(600, notified.get());
			assertEquals(600, app.getWorkspace().getOverlayWidth());
		});
	}

	/**
	 * Verifica que o painel overlay projeta sombra na faixa à esquerda dele.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void overlayDesenhaSombraNaBordaEsquerda() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			layout(app, 1000, 700);
			com.dsg.ui.componente.SidePanelWorkspace workspace = app.getWorkspace();
			int x = workspace.getWidth() - 300 - 2;
			int y = workspace.getHeight() / 2;
			java.awt.image.BufferedImage before = new java.awt.image.BufferedImage(
					workspace.getWidth(), workspace.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D beforeGraphics = before.createGraphics();
			workspace.paint(beforeGraphics);
			beforeGraphics.dispose();

			app.addSidePanel(SidePanelDefinition.builder()
					.id("over-shadow").title("Overlay").mode(SidePanelMode.OVERLAY)
					.preferredWidth(300).minWidth(200).build(), "plugin", new JPanel());
			app.openSidePanel("over-shadow");
			layout(app, 1000, 700);
			java.awt.image.BufferedImage after = new java.awt.image.BufferedImage(
					workspace.getWidth(), workspace.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D afterGraphics = after.createGraphics();
			workspace.paint(afterGraphics);
			afterGraphics.dispose();

			assertTrue(brightness(after.getRGB(x, y)) < brightness(before.getRGB(x, y)));
		});
	}

	/**
	 * Calcula a soma dos canais RGB de um pixel.
	 * @param rgb valor ARGB do pixel
	 * @return soma dos canais vermelho, verde e azul
	 */
	private static int brightness(int rgb) {
		return ((rgb >> 16) & 0xff) + ((rgb >> 8) & 0xff) + (rgb & 0xff);
	}

	/**
	 * Localiza recursivamente um componente pelo nome.
	 * @param root componente raiz
	 * @param name nome procurado
	 * @return componente encontrado ou {@code null}
	 */
	private static Component findComponentByName(Component root, String name) {
		if (name.equals(root.getName())) {
			return root;
		}
		if (root instanceof Container container) {
			for (Component child : container.getComponents()) {
				Component found = findComponentByName(child, name);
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
	private static MouseEvent mouseAt(Component source, int id, int screenX) {
		return new MouseEvent(source, id, System.currentTimeMillis(), MouseEvent.BUTTON1_DOWN_MASK,
				2, 10, 1, false, MouseEvent.BUTTON1) {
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
	 * Controller de teste que contabiliza a execução dos hooks de ciclo de vida.
	 * <p>
	 * Usado para verificar quando controllers de painéis laterais são inicializados,
	 * ocultados, descartados e reaproveitados.
	 */
	public static class TrackedController {
		/** Painel retornado por {@link #getPanel()}. */
		private final JPanel panel;
		/** Contador de chamadas a {@code OnInit}. */
		int init;
		/** Contador de chamadas a {@code OnChange}. */
		int change;
		/** Contador de chamadas a {@code OnHide}. */
		int hide;
		/** Contador de chamadas a {@code OnDispose}. */
		int dispose;

		/**
		 * Cria o controller com o painel informado.
		 * @param panel painel que será retornado ao host
		 */
		public TrackedController(JPanel panel) {
			this.panel = panel;
		}

		/**
		 * Retorna o painel associado ao controller.
		 * @return painel informado no construtor
		 */
		public JPanel getPanel() {
			return panel;
		}

		/**
		 * Hook de inicialização do controller.
		 * @param host host da interface associado ao controller
		 */
		@com.dsg.nexusmod.ui.lifecycle.OnInit
		void init(UiHost host) {
			init++;
		}

		/**
		 * Hook de mudança/alteração do controller.
		 * @param host host da interface associado ao controller
		 */
		@com.dsg.nexusmod.ui.lifecycle.OnChange
		void change(UiHost host) {
			change++;
		}

		/**
		 * Hook chamado ao ocultar o controller.
		 */
		@com.dsg.nexusmod.ui.lifecycle.OnHide
		void hide() {
			hide++;
		}

		/**
		 * Hook chamado ao descartar o controller.
		 */
		@com.dsg.nexusmod.ui.lifecycle.OnDispose
		void dispose() {
			dispose++;
		}
	}

	/**
	 * Cria uma definição de painel lateral simples com id, título e modo.
	 * @param id identificador do painel
	 * @param title título exibido no painel
	 * @param mode modo de exibição (docked ou overlay)
	 * @return definição do painel lateral
	 */
	private static SidePanelDefinition panel(String id, String title, SidePanelMode mode) {
		return SidePanelDefinition.builder().id(id).title(title).mode(mode).build();
	}

	/**
	 * Executa um trecho de código na EDT e propaga falhas ocorridas lá.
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

	/**
	 * Define o tamanho informado para o aplicativo e força o layout da árvore de
	 * componentes.
	 * @param app aplicativo a redimensionar
	 * @param w largura em pixels
	 * @param h altura em pixels
	 */
	private static void layout(JPanelApp app, int w, int h) {
		app.setSize(w, h);
		layoutTree(app);
	}

	/**
	 * Executa {@code doLayout()} recursivamente em containers e seus filhos.
	 * @param component componente raiz do layout
	 */
	private static void layoutTree(Component component) {
		if (component instanceof Container container) {
			container.doLayout();
			for (Component child : container.getComponents()) {
				layoutTree(child);
			}
		}
	}

	/**
	 * Simula um clique com o botão esquerdo em um label.
	 * @param label label que receberá o evento de clique
	 */
	private static void click(JLabel label) {
		label.dispatchEvent(new MouseEvent(label, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 4, 4, 1,
				false, MouseEvent.BUTTON1));
	}

	/**
	 * Procura um label com o tooltip especificado dentro da árvore de componentes.
	 * @param root componente raiz da busca
	 * @param tooltip texto do tooltip procurado
	 * @return o primeiro label encontrado, ou {@code null} se não houver
	 */
	private static JLabel findLabelByTooltip(Container root, String tooltip) {
		for (JLabel label : findAll(root, JLabel.class)) {
			if (tooltip.equals(label.getToolTipText())) {
				return label;
			}
		}
		return null;
	}

	/**
	 * Busca recursivamente todos os componentes de um determinado tipo.
	 * @param <T> tipo dos componentes procurados
	 * @param root componente raiz da busca
	 * @param type classe do tipo procurado
	 * @return lista com todos os componentes encontrados
	 */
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
