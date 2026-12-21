package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.swing.JPanel;

import org.junit.jupiter.api.Test;

class MermarTelaControllerTest {

	@Test
	void timerIniciaEmOnInitEParaEmOnDispose() {
		MermarTelaController controller = new MermarTelaController();
		assertFalse(controller.tabuleiro().isAnimando());

		controller.onInit();
		assertTrue(controller.tabuleiro().isAnimando());

		controller.onDispose();
		assertFalse(controller.tabuleiro().isAnimando());
	}

	@Test
	void timerParaEmOnHide() {
		MermarTelaController controller = new MermarTelaController();
		controller.onInit();
		assertTrue(controller.tabuleiro().isAnimando());

		controller.onHide();
		assertFalse(controller.tabuleiro().isAnimando());
	}

	@Test
	void painelCentralContemTabuleiro() {
		MermarTelaController controller = new MermarTelaController();
		JPanel panel = controller.getPanel();

		assertSame(panel, controller.getPanel());
		assertInstanceOf(TabuleiroPanel.class, controller.tabuleiro());
		assertSame(controller.tabuleiro().getParent(), panel);
		assertInstanceOf(InformacoesPanel.class, controller.informacoesPanel());
		assertSame(controller.informacoesPanel().getParent(), panel);
	}
}
