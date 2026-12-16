package com.dsg.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.event.MouseEvent;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JSeparator;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.ui.FooterAction;
import com.dsg.nexusmod.ui.FooterMenuItem;
import com.dsg.ui.icons.AppIcon;
import com.dsg.ui.icons.AppIcons;
import com.formdev.flatlaf.FlatDarculaLaf;

class FooterActionsTest {

	@Test
	void iconeDePluginFicaEntreLogsEConfiguracoes() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			app.addFooterAction(action("plugin", "p1", 10, "Plugin", AppIcons.get(AppIcon.FILE, 16)), "p1");

			JLabel logLabel = findLabelByTooltip(app, "Logs");
			JLabel settingsLabel = findLabelByTooltip(app, "Configurações globais");
			assertNotNull(logLabel);
			assertNotNull(settingsLabel);

			Container infoPanel = logLabel.getParent();
			assertNotNull(infoPanel);
			GridBagLayout layout = (GridBagLayout) infoPanel.getLayout();
			GridBagConstraints logs = layout.getConstraints(logLabel);
			GridBagConstraints settings = layout.getConstraints(settingsLabel);
			JLabel pluginLabel = findLabelByTooltip(app, "Plugin");
			assertNotNull(pluginLabel);
			Container pluginContainer = pluginLabel.getParent();
			GridBagConstraints plugin = layout.getConstraints(pluginContainer);

			assertEquals(logs.gridx + 1, plugin.gridx);
			assertEquals(plugin.gridx + 1, settings.gridx);
			assertTrue(indexIn(infoPanel, logLabel) < indexIn(infoPanel, pluginContainer));
			assertTrue(indexIn(infoPanel, pluginContainer) < indexIn(infoPanel, settingsLabel));
			assertEquals(16, pluginLabel.getIcon().getIconWidth());
			assertEquals(16, pluginLabel.getIcon().getIconHeight());
		});
	}

	@Test
	void iconesSeguemOrdenacaoEOrdenaEstavel() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			app.setControllerRoot(root());
			app.addFooterAction(action("p3", "p", 30, "Terceiro", icon()), "p");
			app.addFooterAction(action("p1", "p", 10, "Primeiro", icon()), "p");
			app.addFooterAction(action("p2", "p", 20, "Segundo", icon()), "p");
			app.addFooterAction(action("p4", "p", 20, "Quarto", icon()), "p");

			List<String> tooltips = footerTooltips(app);
			assertEquals(List.of("Primeiro", "Segundo", "Quarto", "Terceiro"), tooltips);
		});
	}

	@Test
	void cliqueSemMenuExecutaAcaoDiretaComRoot() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			ControllerRoot root = root();
			app.setControllerRoot(root);
			AtomicReference<ControllerRoot> received = new AtomicReference<>();
			FooterAction action = new TestFooterAction("direta", "Direta", icon()) {
				@Override
				public void onAction(ControllerRoot controllerRoot) {
					received.set(controllerRoot);
				}
			};
			app.addFooterAction(action, "plugin");
			click(findLabelByTooltip(app, "Direta"));

			assertSame(root, received.get());
		});
	}

	@Test
	void cliqueComMenuAbrePopupRecalculadoComSeparadorEDesabilitado() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			ControllerRoot root = root();
			app.setControllerRoot(root);
			AtomicInteger direta = new AtomicInteger();
			AtomicInteger habilitado = new AtomicInteger();
			AtomicInteger desabilitado = new AtomicInteger();
			AtomicReference<ControllerRoot> menuRoot = new AtomicReference<>();
			List<FooterMenuItem> itens = new ArrayList<>();

			FooterAction action = new TestFooterAction("menu", "Menu", icon()) {
				@Override
				public void onAction(ControllerRoot controllerRoot) {
					direta.incrementAndGet();
				}

				@Override
				public List<FooterMenuItem> menuItems() {
					return itens;
				}
			};
			app.addFooterAction(action, "plugin");

			itens.add(new FooterMenuItem("Habilitado", e -> {
				menuRoot.set(e);
				habilitado.incrementAndGet();
			}));
			itens.add(FooterMenuItem.separator());
			itens.add(new FooterMenuItem("Desabilitado", null, false, e -> desabilitado.incrementAndGet()));

			click(findLabelByTooltip(app, "Menu"));
			JPopupMenu popup = app.getOpenFooterPopup();
			assertNotNull(popup);
			assertTrue(popup.isVisible());
			assertEquals(3, popup.getComponentCount());
			assertTrue(popup.getComponent(0) instanceof JMenuItem);
			assertTrue(popup.getComponent(1) instanceof JSeparator);
			assertTrue(popup.getComponent(2) instanceof JMenuItem);

			JMenuItem habilitadoItem = (JMenuItem) popup.getComponent(0);
			JMenuItem desabilitadoItem = (JMenuItem) popup.getComponent(2);
			assertTrue(habilitadoItem.isEnabled());
			assertFalse(desabilitadoItem.isEnabled());

			habilitadoItem.doClick();
			desabilitadoItem.doClick();
			assertEquals(1, habilitado.get());
			assertEquals(0, desabilitado.get());
			assertSame(root, menuRoot.get());
			assertEquals(0, direta.get());
		});
	}

	@Test
	void refreshAtualizaRealceDoIcone() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			TestFooterAction action = new TestFooterAction("ativa", "Ativa", icon());
			app.addFooterAction(action, "plugin");
			JLabel antes = findLabelByTooltip(app, "Ativa");
			assertFalse(antes.isOpaque());

			action.active = true;
			app.refreshFooterActions();
			JLabel depois = findLabelByTooltip(app, "Ativa");
			assertTrue(depois.isOpaque());
			assertEquals(1, footerLabels(app).size());
		});
	}

	@Test
	void removerPorPluginRemoveIconesEFechaPopup() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			app.setControllerRoot(root());
			FooterAction menuAction = new TestFooterAction("menu", "Menu", icon()) {
				@Override
				public List<FooterMenuItem> menuItems() {
					return List.of(new FooterMenuItem("Item", e -> {
					}));
				}
			};
			app.addFooterAction(menuAction, "plugin-a");
			app.addFooterAction(action("outro", "plugin-b", 20, "Outro", icon()), "plugin-b");

			click(findLabelByTooltip(app, "Menu"));
			JPopupMenu popup = app.getOpenFooterPopup();
			assertNotNull(popup);
			assertTrue(popup.isVisible());

			app.removeFooterActionsByPlugin("plugin-a");
			assertEquals(List.of("Outro"), footerTooltips(app));
			assertFalse(popup.isVisible());
			assertEquals(null, app.getOpenFooterPopup());

			app.removeFooterAction("outro");
			assertTrue(footerTooltips(app).isEmpty());
		});
	}

	@Test
	void atualizarMesmoIdSubstituiSemDuplicar() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			app.addFooterAction(action("same", "plugin", 10, "Antigo", icon()), "plugin");
			app.addFooterAction(action("same", "plugin", 10, "Novo", icon()), "plugin");

			assertEquals(List.of("Novo"), footerTooltips(app));
		});
	}

	@Test
	void iconesNativosContinuamPresentes() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			assertNotNull(findLabelByTooltip(app, "Logs"));
			assertNotNull(findLabelByTooltip(app, "Configurações globais"));
			assertNotNull(findLabelByText(app, "Versão 1.0"));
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

	private static ControllerRoot root() {
		return (ControllerRoot) Proxy.newProxyInstance(FooterActionsTest.class.getClassLoader(),
				new Class<?>[] { ControllerRoot.class }, (proxy, method, args) -> null);
	}

	private static Icon icon() {
		return AppIcons.get(AppIcon.FILE, 16);
	}

	private static FooterAction action(String id, String pluginId, int order, String tooltip, Icon icon) {
		return new TestFooterAction(id, tooltip, icon) {
			@Override
			public int order() {
				return order;
			}
		};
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
		GridBagLayout layout = (GridBagLayout) logLabel.getParent().getLayout();
		for (Component component : logLabel.getParent().getComponents()) {
			GridBagConstraints constraints = layout.getConstraints(component);
			if (constraints.gridx == 3 && component instanceof Container container
					&& container.getLayout() instanceof java.awt.FlowLayout) {
				return container;
			}
		}
		throw new AssertionError("Container de ações de plugins não encontrado");
	}

	private static int indexIn(Container container, Component component) {
		return container.getComponentZOrder(component);
	}

	private static JLabel findLabelByTooltip(Container root, String tooltip) {
		for (JLabel label : findAll(root, JLabel.class)) {
			if (tooltip.equals(label.getToolTipText())) {
				return label;
			}
		}
		return null;
	}

	private static JLabel findLabelByText(Container root, String text) {
		for (JLabel label : findAll(root, JLabel.class)) {
			if (text.equals(label.getText())) {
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

	private static class TestFooterAction implements FooterAction {
		private final String id;
		private final String tooltip;
		private final Icon icon;
		boolean active;

		TestFooterAction(String id, String tooltip, Icon icon) {
			this.id = id;
			this.tooltip = tooltip;
			this.icon = icon;
		}

		@Override
		public String id() {
			return id;
		}

		@Override
		public String tooltip() {
			return tooltip;
		}

		@Override
		public Icon icon() {
			return icon;
		}

		@Override
		public boolean active() {
			return active;
		}
	}
}
