package com.dsg.ui.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JButton;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

/**
 * Testes de unidade do {@link ActionDispatcher}.
 * <p>
 * Valida o registro de ações vinculadas ao {@code actionCommand} de botões
 * Swing, bem como o encaminhamento de exceções lançadas pelas ações para o
 * handler de erros configurado. Os testes executam os cliques na EDT.
 */
class ActionDispatcherTest {


	/**
	 * Verifica que a ação registrada é executada ao clicar no botão.
	 * <p>
	 * Cenário: um {@link JButton} com {@code actionCommand} {@code "executar"}
	 * recebe uma ação que marca uma flag booleana. Ação: o botão é clicado. Resultado
	 * esperado: a flag é marcada como {@code true}, confirmando o despacho pelo
	 * {@code actionCommand}.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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

	/**
	 * Verifica que exceções lançadas pela ação são encaminhadas ao handler.
	 * <p>
	 * Cenário: o dispatcher é criado com um handler que captura a exceção em uma
	 * referência, e um botão é associado a uma ação que lança
	 * {@link IllegalStateException} com a mensagem {@code "falha esperada"}. Ação:
	 * o botão é clicado. Resultado esperado: o handler recebe a exceção e a
	 * mensagem capturada é {@code "falha esperada"}.
	 * @throws Exception se a execução na EDT for interrompida
	 */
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
