package com.dsg.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JSeparator;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.ui.FooterActionDefinition;
import com.formdev.flatlaf.FlatDarculaLaf;

class FooterActionsTest {

	@Test
	void iconesDePluginsAparecemNoRodape() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			app.addFooterAction(action("plugin", 10, "Plugin"), "p1");
			assertNotNull(findLabelByTooltip(app, "Plugin"));
			assertNotNull(findLabelByTooltip(app, "Logs"));
			assertNotNull(findLabelByTooltip(app, "Configurações globais"));
		});
	}

	@Test
	void iconesSeguemOrdenacao() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			app.setControllerRoot(root());
			app.addFooterAction(action("p3", 30, "Terceiro"), "p");
			app.addFooterAction(action("p1", 10, "Primeiro"), "p");
			app.addFooterAction(action("p2", 20, "Segundo"), "p");
			app.addFooterAction(action("p4", 20, "Quarto"), "p");
			assertEquals(List.of("Primeiro", "Segundo", "Quarto", "Terceiro"), footerTooltips(app));
		});
	}

	@Test
	void cliqueSemMenuExecutaAcaoDiretaComHost() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			UiHost host = root();
			app.setControllerRoot(host);
			AtomicReference<UiHost> received = new AtomicReference<>();
			FooterActionDefinition action = FooterActionDefinition.builder()
					.id("direta").tooltip("Direta").iconDescription("FileChooser.detailsViewIcon")
					.onAction(received::set).build();
			app.addFooterAction(action, "plugin");
			click(findLabelByTooltip(app, "Direta"));
			assertSame(host, received.get());
		});
	}

	@Test
	void cliqueComMenuAbrePopupComSeparadorEDesabilitado() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			UiHost host = root();
			app.setControllerRoot(host);
			AtomicInteger habilitado = new AtomicInteger();
			AtomicInteger desabilitado = new AtomicInteger();
			AtomicReference<UiHost> menuRoot = new AtomicReference<>();
			AtomicReference<List<FooterActionDefinition.Item>> itens = new AtomicReference<>(List.of());
			FooterActionDefinition action = FooterActionDefinition.builder()
					.id("menu").tooltip("Menu").iconDescription("FileChooser.listViewIcon")
					.items(() -> itens.get()).build();
			app.addFooterAction(action, "plugin");
			itens.set(List.of(
					new FooterActionDefinition.Item("Habilitado", hostValue -> {
						menuRoot.set(hostValue);
						habilitado.incrementAndGet();
					}),
					FooterActionDefinition.Item.separator(),
					new FooterActionDefinition.Item("Desabilitado", null, false, hostValue -> desabilitado.incrementAndGet())));

			click(findLabelByTooltip(app, "Menu"));
			JPopupMenu popup = app.getOpenFooterPopup();
			assertNotNull(popup);
			assertEquals(3, popup.getComponentCount());
			assertTrue(popup.getComponent(0) instanceof JMenuItem);
			assertTrue(popup.getComponent(1) instanceof JSeparator);
			assertTrue(popup.getComponent(2) instanceof JMenuItem);
			((JMenuItem) popup.getComponent(0)).doClick();
			((JMenuItem) popup.getComponent(2)).doClick();
			assertEquals(1, habilitado.get());
			assertEquals(0, desabilitado.get());
			assertSame(host, menuRoot.get());
		});
	}

	@Test
	void refreshAtualizaRealceDoIcone() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			AtomicBoolean active = new AtomicBoolean();
			FooterActionDefinition action = FooterActionDefinition.builder()
					.id("ativa").tooltip("Ativa").iconDescription("FileChooser.detailsViewIcon")
					.active(active::get).build();
			app.addFooterAction(action, "plugin");
			assertFalse(findLabelByTooltip(app, "Ativa").isOpaque());
			active.set(true);
			app.refreshFooterActions();
			assertTrue(findLabelByTooltip(app, "Ativa").isOpaque());
		});
	}

	@Test
	void removerPorPluginRemoveIconesEFechaPopup() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			app.setControllerRoot(root());
			FooterActionDefinition menuAction = FooterActionDefinition.builder()
					.id("menu").tooltip("Menu").iconDescription("FileChooser.listViewIcon")
					.items(() -> List.of(new FooterActionDefinition.Item("Item", host -> {
					}))).build();
			app.addFooterAction(menuAction, "plugin-a");
			app.addFooterAction(action("outro", 20, "Outro"), "plugin-b");
			click(findLabelByTooltip(app, "Menu"));
			assertNotNull(app.getOpenFooterPopup());
			app.removeFooterActionsByPlugin("plugin-a");
			assertEquals(List.of("Outro"), footerTooltips(app));
			assertNull(app.getOpenFooterPopup());
			app.removeFooterAction("outro");
			assertTrue(footerTooltips(app).isEmpty());
		});
	}

	@Test
	void atualizarMesmoIdSubstituiSemDuplicar() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			app.addFooterAction(action("same", 10, "Antigo"), "plugin");
			app.addFooterAction(action("same", 10, "Novo"), "plugin");
			assertEquals(List.of("Novo"), footerTooltips(app));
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

	private static UiHost root() {
		return (UiHost) Proxy.newProxyInstance(FooterActionsTest.class.getClassLoader(),
				new Class<?>[] { UiHost.class }, (proxy, method, args) -> null);
	}

	private static FooterActionDefinition action(String id, int order, String tooltip) {
		return FooterActionDefinition.builder()
				.id(id).tooltip(tooltip).order(order)
				.iconDescription("FileChooser.detailsViewIcon")
				.build();
	}

	private static void click(JLabel label) {
		assertNotNull(label);
		label.dispatchEvent(new MouseEvent(label, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 4, 4, 1,
				false, MouseEvent.BUTTON1));
	}

	private static List<JLabel> footerLabels(JPanelApp app) {
		Container container = footerContainer(app);
		List<JLabel> result = new ArrayList<>();
		for (Component component : container.getComponents()) {
			if (component instanceof JLabel label) {
				result.add(label);
			}
		}
		return result;
	}

	private static List<String> footerTooltips(JPanelApp app) {
		return footerLabels(app).stream().map(JLabel::getToolTipText).toList();
	}

	private static Container footerContainer(JPanelApp app) {
		JLabel logLabel = findLabelByTooltip(app, "Logs");
		assertNotNull(logLabel);
		java.awt.GridBagLayout layout = (java.awt.GridBagLayout) logLabel.getParent().getLayout();
		for (Component component : logLabel.getParent().getComponents()) {
			java.awt.GridBagConstraints constraints = layout.getConstraints(component);
			if (constraints.gridx == 3 && component instanceof Container container
					&& container.getLayout() instanceof java.awt.FlowLayout) {
				return container;
			}
		}
		throw new AssertionError("Container de ações de plugins não encontrado");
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
