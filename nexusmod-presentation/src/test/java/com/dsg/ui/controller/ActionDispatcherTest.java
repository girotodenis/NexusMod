package com.dsg.ui.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JButton;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

class ActionDispatcherTest {

	@Test
	void despachaAcaoPeloActionCommandDoBotao() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			ActionDispatcher dispatcher = new ActionDispatcher();
			JButton button = new JButton("Executar");
			button.setActionCommand("executar");
			AtomicBoolean executed = new AtomicBoolean();
			dispatcher.registerAction(button, () -> executed.set(true));

			button.doClick();

			assertTrue(executed.get());
		});
	}

	@Test
	void encaminhaFalhaDaAcaoParaHandlerConfigurado() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			AtomicReference<Exception> captured = new AtomicReference<>();
			ActionDispatcher dispatcher = new ActionDispatcher(captured::set);
			JButton button = new JButton("Falhar");
			button.setActionCommand("falhar");
			dispatcher.registerAction(button, () -> {
				throw new IllegalStateException("falha esperada");
			});

			button.doClick();

			assertEquals("falha esperada", captured.get().getMessage());
		});
	}
}
