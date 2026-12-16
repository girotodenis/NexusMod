package com.dsg.nexusmod.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.Icon;
import javax.swing.JFrame;
import javax.swing.JPanel;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.controller.AbstractEventListener;
import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.controller.MenuItem;

class UIExtensionContractsTest {

	@Test
	void sidePanelContributorDefaults() {
		SidePanelContributor contributor = new SidePanelContributor() {
			@Override
			public String id() {
				return "painel";
			}

			@Override
			public String title() {
				return "Painel";
			}

			@Override
			public ControllerContent<? extends JPanel> createController() {
				return new ControllerContent<JPanel>() {
					@Override
					public JPanel getPanel() {
						return new JPanel();
					}
				};
			}
		};

		assertEquals("painel", contributor.id());
		assertEquals("Painel", contributor.title());
		assertNull(contributor.icon());
		assertEquals(SidePanelMode.DOCKED, contributor.mode());
		assertEquals(380, contributor.preferredWidth());
		assertEquals(280, contributor.minWidth());
		assertEquals(0, contributor.maxWidth());
		assertTrue(contributor.collapsible());
		assertFalse(contributor.startCollapsed());
		assertEquals(100, contributor.order());
	}

	@Test
	void footerActionDefaults() {
		Icon icon = new Icon() {
			@Override
			public void paintIcon(java.awt.Component c, java.awt.Graphics g, int x, int y) {
			}

			@Override
			public int getIconWidth() {
				return 16;
			}

			@Override
			public int getIconHeight() {
				return 16;
			}
		};
		FooterAction action = new FooterAction() {
			@Override
			public String id() {
				return "acao";
			}

			@Override
			public String tooltip() {
				return "Ação";
			}

			@Override
			public Icon icon() {
				return icon;
			}
		};

		assertEquals("acao", action.id());
		assertEquals("Ação", action.tooltip());
		assertSame(icon, action.icon());
		assertEquals(100, action.order());
		assertTrue(action.menuItems().isEmpty());
		assertFalse(action.active());
		action.onAction(new FakeControllerRoot());
	}

	@Test
	void footerMenuItemImmutableAndSeparator() {
		FooterMenuItem simple = new FooterMenuItem("Abrir", root -> {
		});
		assertEquals("Abrir", simple.text());
		assertNull(simple.icon());
		assertTrue(simple.enabled());
		assertFalse(simple.isSeparator());

		AtomicReference<ControllerRoot> received = new AtomicReference<>();
		FooterMenuItem disabled = new FooterMenuItem("Indisponível", null, false, received::set);
		assertFalse(disabled.enabled());
		FakeControllerRoot root = new FakeControllerRoot();
		disabled.action().accept(root);
		assertSame(root, received.get());

		FooterMenuItem separator = FooterMenuItem.separator();
		assertSame(separator, FooterMenuItem.separator());
		assertTrue(separator.isSeparator());
		assertNull(separator.text());
		assertNull(separator.icon());
		assertFalse(separator.enabled());
		assertNull(separator.action());
	}

	@Test
	void controllerRootSidePanelDefaultsAreNoOp() {
		FakeControllerRoot root = new FakeControllerRoot();
		root.refreshFooterActions();
		root.openSidePanel("painel");
		root.toggleSidePanel("painel");
		root.collapseSidePanel();
		root.expandSidePanel();
		root.closeSidePanel();
		assertFalse(root.isSidePanelOpen());
		assertFalse(root.isSidePanelCollapsed());
	}

	private static class FakeControllerRoot implements ControllerRoot {

		private final AtomicInteger fired = new AtomicInteger();

		@Override
		public <T> void fireEvent(T event) {
			fired.incrementAndGet();
		}

		@Override
		public <T> void fireEvent(String event, T date) {
			fired.incrementAndGet();
		}

		@Override
		public <T> void menuEvent(String menu, String event, T date) {
			fired.incrementAndGet();
		}

		@Override
		public <T> void registerEvent(Class<T> eventClass, AbstractEventListener<T> eventListener) {
		}

		@Override
		public <T> void registerEvent(String event, AbstractEventListener<T> eventListener) {
		}

		@Override
		public void addMenuItem(MenuItem menuItem) {
		}

		@Override
		public void showContent(ControllerContent<? extends JPanel> controller) {
		}

		@Override
		public void addNotification(String message, TaskNotificationType type) {
		}

		@Override
		public void removeMenu(String string) {
		}

		@Override
		public void removeMenuByPlugin(String pluginId) {
		}

		@Override
		public JFrame getFrame() {
			return null;
		}

		@Override
		public void updateAll(Class lookAndFeel) {
		}
	}
}
