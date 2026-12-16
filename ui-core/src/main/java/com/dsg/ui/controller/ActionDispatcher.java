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
 * {@link ActionEvent}. Substitui o comportamento de despacho herdado de
 * {@link AbstractController}.
 */
public class ActionDispatcher implements ActionListener {

	private final Map<String, Action> actions = new HashMap<>();
	private final Consumer<Exception> exceptionHandler;

	public ActionDispatcher() {
		this(ex -> JOptionPane.showMessageDialog(null, ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE));
	}

	public ActionDispatcher(Consumer<Exception> exceptionHandler) {
		this.exceptionHandler = exceptionHandler != null ? exceptionHandler
				: ex -> JOptionPane.showMessageDialog(null, ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
	}

	public void registerAction(JButton source, Action action) {
		if (source.getActionCommand() == null) {
			throw new RuntimeException("Componente (Button) sem acao definida!");
		}
		source.addActionListener(this);
		registerAction(source.getActionCommand(), action);
	}

	public void registerAction(String actionCommand, Action action) {
		if (actionCommand == null) {
			throw new IllegalArgumentException("actionCommand não pode ser nulo");
		}
		if (action != null) {
			actions.put(actionCommand, action);
		}
	}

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

	public Action getAction(String actionCommand) {
		return actions.get(actionCommand);
	}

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
