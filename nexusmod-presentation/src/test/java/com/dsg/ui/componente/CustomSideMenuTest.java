package com.dsg.ui.componente;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.swing.JButton;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.dsg.ui.icons.AppIcon;
import com.dsg.ui.icons.AppIcons;

class CustomSideMenuTest {

	@Test
	void larguraAutomaticaAcompanhaConteudoDoMenu() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			CustomSideMenu menu = new CustomSideMenu();
			menu.setWidthMode(true, CustomSideMenu.DEFAULT_EXPANDED_WIDTH);
			menu.addMenuItem(new ItemMenu("Item", AppIcons.get(AppIcon.FILE, 20), item -> {
			}, null));
			int curto = menu.getExpandedWidth();

			menu.addMenuItem(new ItemMenu("Item com um texto bem comprido para forcar o ajuste automatico",
					AppIcons.get(AppIcon.FILE, 20), item -> {
					}, null));
			int longo = menu.getExpandedWidth();

			assertEquals(CustomSideMenu.MIN_EXPANDED_WIDTH, curto);
			assertTrue(longo > curto);
			assertTrue(longo <= CustomSideMenu.MAX_EXPANDED_WIDTH);
		});
	}

	@Test
	void larguraFixaEhRespeitada() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			CustomSideMenu menu = new CustomSideMenu();
			menu.setWidthMode(false, 320);
			menu.addMenuItem(new ItemMenu("Item", AppIcons.get(AppIcon.FILE, 20), item -> {
			}, null));

			assertFalse(menu.isAutoWidth());
			assertEquals(320, menu.getExpandedWidth());
			assertEquals(320, menu.getPreferredSize().width);

			menu.setWidthMode(false, 9999);
			assertEquals(CustomSideMenu.MAX_EXPANDED_WIDTH, menu.getConfiguredExpandedWidth());
		});
	}

	@Test
	void botaoAlternaEstadoDoMenu() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			CustomSideMenu menu = new CustomSideMenu();
			JButton toggle = findToggleButton(menu);
			toggle.doClick();
			assertFalse(menu.isExpanded());
			toggle.doClick();
			assertTrue(menu.isExpanded());
		});
	}

	private static JButton findToggleButton(CustomSideMenu menu) {
		for (java.awt.Component component : menu.getComponents()) {
			if (component instanceof javax.swing.JPanel panel) {
				for (java.awt.Component child : panel.getComponents()) {
					if (child instanceof JButton button) {
						return button;
					}
				}
			}
		}
		throw new IllegalStateException("Botão de alternar menu não encontrado");
	}
}
