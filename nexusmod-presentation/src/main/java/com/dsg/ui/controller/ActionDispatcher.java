package com.dsg.ui.controller;

import java.awt.Button;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JOptionPane;

/**
 * Associa ações a comandos de componentes Swing e as despacha a partir de
 * {@link ActionEvent}. Substitui o comportamento de despacho herdado do
 * legado {@code AbstractController}.
 *
 * <p>Funcionamento: cada botão ({@link JButton}, {@link AbstractButton} ou
 * {@link Button}) possui um {@code actionCommand} textual. O dispatcher
 * mantém um mapa de {@code actionCommand} para {@link Action}; ao receber um
 * {@link ActionEvent} de um componente registrado, localiza a ação
 * correspondente e chama {@link Action#executar()}.</p>
 *
 * <p>Exceções lançadas pela ação são capturadas e repassadas ao
 * {@link Consumer} de tratamento configurado (por padrão, um
 * {@link JOptionPane} de erro). O dispatcher é um
 * {@link ActionListener}, portanto o despacho ocorre na EDT, a thread de
 * eventos do Swing; ações custosas devem delegar para threads de fundo.</p>
 *
 * @see Action
 * @see AbstractAction
 */
public class ActionDispatcher implements ActionListener {

	/** Mapa de comando textual do botão para a ação correspondente. */
	private final Map<String, Action> actions = new HashMap<>();
	/** Estratégia de tratamento de exceções disparadas pelas ações. */
	private final Consumer<Exception> exceptionHandler;

	/**
	 * Cria o dispatcher com o tratamento padrão de exceções: exibe um
	 * {@link JOptionPane} com o texto do erro.
	 */
	public ActionDispatcher() {
		this(ex -> JOptionPane.showMessageDialog(null, ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE));
	}

	/**
	 * Cria o dispatcher com um tratador de exceções personalizado.
	 *
	 * @param exceptionHandler consumidor de exceções; se {@code null}, usa o
	 *                         diálogo padrão
	 */
	public ActionDispatcher(Consumer<Exception> exceptionHandler) {
		this.exceptionHandler = exceptionHandler != null ? exceptionHandler
				: ex -> JOptionPane.showMessageDialog(null, ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
	}

	/**
	 * Registra um botão Swing e associa seu {@code actionCommand} a uma ação,
	 * adicionando este dispatcher como ouvinte do botão.
	 *
	 * @param source botão que disparará a ação
	 * @param action ação a executar
	 * @throws RuntimeException se o botão não possuir {@code actionCommand}
	 */
	public void registerAction(JButton source, Action action) {
		if (source.getActionCommand() == null) {
			throw new RuntimeException("Componente (Button) sem acao definida!");
		}
		source.addActionListener(this);
		registerAction(source.getActionCommand(), action);
	}

	/**
	 * Registra uma ação associada a um comando textual.
	 *
	 * @param actionCommand comando textual do botão; não pode ser {@code null}
	 * @param action ação a associar; ignorada se {@code null}
	 * @throws IllegalArgumentException se {@code actionCommand} for
	 *                                  {@code null}
	 */
	public void registerAction(String actionCommand, Action action) {
		if (actionCommand == null) {
			throw new IllegalArgumentException("actionCommand não pode ser nulo");
		}
		if (action != null) {
			actions.put(actionCommand, action);
		}
	}

	/**
	 * Localiza a ação correspondente ao evento, a partir do
	 * {@code actionCommand} do componente de origem.
	 *
	 * @param actionEvent evento gerado pelo componente
	 * @return ação registrada ou {@code null} se o evento for nulo, a origem
	 *         não for um botão reconhecido ou o comando não estiver mapeado
	 */
	public Action getAction(ActionEvent actionEvent) {
		if (actionEvent == null) {
			return null;
		}
		if (actionEvent.getSource() instanceof AbstractButton button) {
			return actions.get(button.getActionCommand());
		}
		if (actionEvent.getSource() instanceof Button button) {
			return actions.get(button.getActionCommand());
		}
		return null;
	}

	/**
	 * Retorna a ação registrada para um comando textual.
	 *
	 * @param actionCommand comando textual
	 * @return ação correspondente ou {@code null} se não registrada
	 */
	public Action getAction(String actionCommand) {
		return actions.get(actionCommand);
	}

	/**
	 * Trata o evento de ação do Swing: localiza a ação pela origem do evento
	 * e a executa, encaminhando qualquer exceção ao tratador configurado.
	 *
	 * <p>Se o evento for nulo ou não houver ação registrada para o comando,
	 * nada acontece. Um {@link ClassCastException} inesperado é convertido em
	 * {@link IllegalArgumentException} e reportado ao tratador.</p>
	 *
	 * @param actionEvent evento de ação gerado pelo botão
	 */
	@Override
	public void actionPerformed(ActionEvent actionEvent) {
		try {
			Action action = getAction(actionEvent);
			if (action != null) {
				try {
					action.executar();
				} catch (Exception ex) {
					exceptionHandler.accept(ex);
				}
			}
		} catch (ClassCastException e) {
			exceptionHandler.accept(
					new IllegalArgumentException("Action source não é um Abstractbutton/Button: " + actionEvent));
		}
	}
}
