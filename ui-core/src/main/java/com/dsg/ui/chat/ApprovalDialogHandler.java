package com.dsg.ui.chat;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.lang.reflect.InvocationTargetException;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import com.dsg.nexusmod.chat.ToolApprovalDecision;
import com.dsg.nexusmod.chat.ToolApprovalHandler;
import com.dsg.nexusmod.chat.ToolApprovalRequest;

/**
 * Diálogo modal de aprovação de ferramenta. Pode ser chamado de qualquer
 * thread; o diálogo sempre é exibido e resolvido na EDT. Sem interface gráfica,
 * a aprovação é negada por segurança.
 */
public class ApprovalDialogHandler implements ToolApprovalHandler {

	private final Component parent;

	public ApprovalDialogHandler() {
		this(null);
	}

	public ApprovalDialogHandler(Component parent) {
		this.parent = parent;
	}

	@Override
	public ToolApprovalDecision requestApproval(ToolApprovalRequest request) {
		if (request == null) {
			return ToolApprovalDecision.deny("Pedido de aprovação ausente");
		}
		if (GraphicsEnvironment.isHeadless()) {
			return ToolApprovalDecision.deny("Aprovação indisponível sem interface gráfica");
		}
		if (SwingUtilities.isEventDispatchThread()) {
			return showDialog(request);
		}
		AtomicReference<ToolApprovalDecision> result = new AtomicReference<>(
				ToolApprovalDecision.cancel("Aprovação cancelada"));
		try {
			SwingUtilities.invokeAndWait(() -> result.set(showDialog(request)));
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return ToolApprovalDecision.cancel("Aprovação interrompida");
		} catch (InvocationTargetException e) {
			return ToolApprovalDecision.deny("Falha ao exibir aprovação: " + describe(e.getCause()));
		}
		return result.get();
	}

	private ToolApprovalDecision showDialog(ToolApprovalRequest request) {
		try {
			JPanel panel = new JPanel(new BorderLayout(0, 8));
			panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
			JLabel header = new JLabel("Permitir a execução da ferramenta \"" + request.call().toolName() + "\"?");
			panel.add(header, BorderLayout.NORTH);
			JTextArea details = new JTextArea(buildDetails(request));
			details.setEditable(false);
			details.setLineWrap(true);
			details.setWrapStyleWord(true);
			details.setOpaque(false);
			JScrollPane scroll = new JScrollPane(details);
			scroll.setPreferredSize(new Dimension(420, 160));
			scroll.setBorder(BorderFactory.createEmptyBorder());
			panel.add(scroll, BorderLayout.CENTER);
			Object[] options = { "Permitir", "Negar", "Cancelar" };
			int choice = JOptionPane.showOptionDialog(parent, panel, "Aprovação necessária",
					JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
			return switch (choice) {
				case 0 -> ToolApprovalDecision.allow();
				case 1 -> ToolApprovalDecision.deny("Aprovação negada pelo usuário");
				case 2 -> ToolApprovalDecision.cancel("Aprovação cancelada pelo usuário");
				default -> ToolApprovalDecision.cancel("Diálogo de aprovação fechado");
			};
		} catch (RuntimeException e) {
			return ToolApprovalDecision.deny("Não foi possível solicitar aprovação: " + describe(e));
		}
	}

	private static String buildDetails(ToolApprovalRequest request) {
		StringBuilder details = new StringBuilder();
		String description = request.tool().description();
		if (description != null && !description.isBlank()) {
			details.append(description).append('\n');
		}
		details.append("Chamada: ").append(request.call().id()).append('\n');
		Map<String, Object> arguments = request.call().arguments();
		if (arguments.isEmpty()) {
			details.append("Argumentos: (nenhum)");
		} else {
			details.append("Argumentos: ").append(arguments);
		}
		return details.toString();
	}

	private static String describe(Throwable error) {
		if (error == null) {
			return "erro desconhecido";
		}
		String message = error.getMessage();
		return message == null || message.isBlank() ? error.getClass().getSimpleName()
				: error.getClass().getSimpleName() + ": " + message;
	}
}
