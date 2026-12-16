package com.dsg.ui.chat;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.GraphicsEnvironment;
import java.lang.reflect.InvocationTargetException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.util.concurrent.atomic.AtomicReference;

import com.dsg.nexusmod.chat.ToolApprovalDecision;
import com.dsg.nexusmod.chat.ToolApprovalHandler;
import com.dsg.nexusmod.chat.ToolApprovalRequest;
import com.dsg.nexusmod.security.SecretRedactor;

/**
 * Diálogo modal de aprovação de ferramenta. Pode ser chamado de qualquer
 * thread; o diálogo sempre é exibido e resolvido na EDT. Sem interface gráfica,
 * a aprovação é negada por segurança.
 */
public class ApprovalDialogHandler implements ToolApprovalHandler {

	private final Component parent;
	private final Duration timeout;
	private final SecretRedactor redactor;

	public ApprovalDialogHandler() {
		this(null, null, new SecretRedactor());
	}

	public ApprovalDialogHandler(Component parent) {
		this(parent, null, new SecretRedactor());
	}

	public ApprovalDialogHandler(Component parent, Duration timeout) {
		this(parent, timeout, new SecretRedactor());
	}

	public ApprovalDialogHandler(Component parent, Duration timeout, SecretRedactor redactor) {
		this.parent = parent;
		this.timeout = timeout;
		this.redactor = redactor == null ? new SecretRedactor() : redactor;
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
			Window owner = parent == null ? null
					: parent instanceof Window window ? window : SwingUtilities.getWindowAncestor(parent);
			AtomicReference<ToolApprovalDecision> decision = new AtomicReference<>(
					ToolApprovalDecision.deny("Aprovação não confirmada (negada por padrão)"));

			JPanel panel = new JPanel(new BorderLayout(0, 8));
			panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
			JLabel header = new JLabel("Permitir a execução da ferramenta \"" + request.call().toolName() + "\"?");
			panel.add(header, BorderLayout.NORTH);
			JTextArea details = new JTextArea(formatDetails(request, timeout, redactor));
			details.setEditable(false);
			details.setLineWrap(true);
			details.setWrapStyleWord(true);
			details.setOpaque(false);
			JScrollPane scroll = new JScrollPane(details);
			scroll.setPreferredSize(new Dimension(420, 160));
			scroll.setBorder(BorderFactory.createEmptyBorder());
			panel.add(scroll, BorderLayout.CENTER);

			JPanel actions = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 4, 0));
			JButton allowButton = new JButton("Permitir");
			JButton denyButton = new JButton("Negar");
			JButton cancelButton = new JButton("Cancelar");
			actions.add(allowButton);
			actions.add(denyButton);
			actions.add(cancelButton);
			panel.add(actions, BorderLayout.SOUTH);

			JDialog dialog = new JDialog(owner, "Aprovação necessária", java.awt.Dialog.ModalityType.APPLICATION_MODAL);
			dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
			dialog.setContentPane(panel);
			dialog.getRootPane().setDefaultButton(denyButton);
			allowButton.addActionListener(e -> {
				decision.set(ToolApprovalDecision.allow());
				dialog.dispose();
			});
			denyButton.addActionListener(e -> {
				decision.set(ToolApprovalDecision.deny("Aprovação negada pelo usuário"));
				dialog.dispose();
			});
			cancelButton.addActionListener(e -> {
				decision.set(ToolApprovalDecision.cancel("Aprovação cancelada pelo usuário"));
				dialog.dispose();
			});
			dialog.addWindowListener(new WindowAdapter() {
				@Override
				public void windowClosing(WindowEvent e) {
					decision.set(ToolApprovalDecision.deny("Diálogo de aprovação fechado (negado por padrão)"));
					dialog.dispose();
				}
			});
			javax.swing.KeyStroke escape = javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0);
			dialog.getRootPane().registerKeyboardAction(e -> {
				decision.set(ToolApprovalDecision.cancel("Aprovação cancelada pelo usuário"));
				dialog.dispose();
			}, escape, javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);

			boolean timed = timeout != null && !timeout.isZero() && !timeout.isNegative();
			Timer timer = null;
			if (timed) {
				int delay = (int) Math.min(Integer.MAX_VALUE, Math.max(1L, timeout.toMillis()));
				timer = new Timer(delay, event -> {
					decision.set(ToolApprovalDecision.deny("Aprovação expirada após "
							+ Math.max(1L, timeout.toSeconds()) + " s"));
					if (dialog.isDisplayable()) {
						dialog.dispose();
					}
				});
				timer.setRepeats(false);
				timer.start();
			}
			try {
				dialog.pack();
				dialog.setLocationRelativeTo(parent);
				dialog.setVisible(true);
			} finally {
				if (timer != null) {
					timer.stop();
				}
				dialog.dispose();
			}
			return decision.get();
		} catch (RuntimeException e) {
			return ToolApprovalDecision.deny("Não foi possível solicitar aprovação: " + describe(e));
		}
	}

	static String formatDetails(ToolApprovalRequest request, Duration timeout, SecretRedactor redactor) {
		StringBuilder details = new StringBuilder();
		details.append("Ferramenta: ").append(request.call().toolName()).append('\n');
		String description = request.tool().description();
		if (description != null && !description.isBlank()) {
			details.append(description).append('\n');
		}
		details.append("Chamada: ").append(request.call().id()).append('\n');
		if (timeout != null && !timeout.isZero() && !timeout.isNegative()) {
			details.append("Tempo limite para aprovação: ")
					.append(Math.max(1L, timeout.toSeconds())).append(" s (expira negando)\n");
		}
		details.append("Negado por padrão: é necessária uma escolha explícita.\n");
		Map<String, Object> arguments = redactor.redactArguments(request.call().arguments());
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
