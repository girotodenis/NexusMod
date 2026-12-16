package com.dsg.ui.chat;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import com.dsg.nexusmod.chat.ChatProvider;
import com.dsg.nexusmod.chat.ChatRole;
import com.dsg.nexusmod.chat.ChatToolRegistry;
import com.dsg.nexusmod.chat.ToolApprovalHandler;

/**
 * Painel Swing reutilizável de chat. Não registra menus nem estado global;
 * recebe provider, registro de ferramentas e aprovação por injeção. O painel é
 * dono do ciclo de vida do {@link ChatController} recebido: fechar o painel
 * cancela trabalho, remove listeners e desliga o executor.
 */
public class ChatPanel extends JPanel implements AutoCloseable, ChatViewListener {

	private static final long serialVersionUID = 1L;
	private static final int FALLBACK_CONTENT_WIDTH = 520;

	private final ChatController controller;
	private final JPanel messagesPanel = new JPanel();
	private final JScrollPane messagesScroll;
	private final JTextArea inputArea = new JTextArea(3, 40);
	private final JButton sendButton = new JButton("Enviar");
	private final JButton cancelButton = new JButton("Cancelar");
	private final JLabel streamingLabel = new JLabel("Gerando resposta...");
	private final AtomicBoolean closed = new AtomicBoolean(false);

	public ChatPanel(ChatProvider provider, ChatToolRegistry toolRegistry, ToolApprovalHandler approvalHandler) {
		this(new ChatController(provider, toolRegistry, approvalHandler));
	}

	public ChatPanel(ChatController controller) {
		this.controller = Objects.requireNonNull(controller, "controller");
		setLayout(new BorderLayout(8, 8));
		setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
		setBackground(uiColor("Panel.background", new Color(0x2B2D30)));

		messagesPanel.setLayout(new BoxLayout(messagesPanel, BoxLayout.Y_AXIS));
		messagesPanel.setOpaque(false);
		messagesScroll = new JScrollPane(messagesPanel);
		messagesScroll.setBorder(BorderFactory.createLineBorder(separatorColor(), 1));
		messagesScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		messagesScroll.getVerticalScrollBar().setUnitIncrement(16);
		add(messagesScroll, BorderLayout.CENTER);

		add(buildInputArea(), BorderLayout.SOUTH);
		controller.addListener(this);
		runOnEdt(() -> {
			if (!closed.get()) {
				renderState(controller.state());
			}
		});
	}

	public ChatController getController() {
		return controller;
	}

	public boolean isClosed() {
		return closed.get();
	}

	private JComponent buildInputArea() {
		JPanel inputPanel = new JPanel(new BorderLayout(6, 6));
		inputPanel.setOpaque(false);

		inputArea.setLineWrap(true);
		inputArea.setWrapStyleWord(true);
		inputArea.setFont(baseFont());
		inputArea.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
		bindInputKeys();
		JScrollPane inputScroll = new JScrollPane(inputArea);
		inputScroll.setBorder(BorderFactory.createLineBorder(separatorColor(), 1));
		inputPanel.add(inputScroll, BorderLayout.CENTER);

		JPanel controls = new JPanel();
		controls.setOpaque(false);
		controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
		sendButton.setAlignmentX(Component.CENTER_ALIGNMENT);
		cancelButton.setAlignmentX(Component.CENTER_ALIGNMENT);
		sendButton.addActionListener(e -> sendInput());
		cancelButton.addActionListener(e -> controller.cancel());
		cancelButton.setEnabled(false);
		controls.add(sendButton);
		controls.add(Box.createVerticalStrut(6));
		controls.add(cancelButton);
		inputPanel.add(controls, BorderLayout.EAST);

		JPanel status = new JPanel(new BorderLayout(8, 0));
		status.setOpaque(false);
		streamingLabel.setFont(baseFont().deriveFont(Font.ITALIC));
		streamingLabel.setForeground(roleColor(ChatRole.ASSISTANT));
		streamingLabel.setVisible(false);
		JLabel hint = new JLabel("Enter envia · Shift+Enter quebra a linha");
		hint.setFont(baseFont().deriveFont(Math.max(10f, baseFont().getSize2D() - 2f)));
		hint.setForeground(secondaryTextColor());
		status.add(streamingLabel, BorderLayout.WEST);
		status.add(hint, BorderLayout.EAST);
		inputPanel.add(status, BorderLayout.SOUTH);
		return inputPanel;
	}

	private void bindInputKeys() {
		inputArea.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "chat-send");
		inputArea.getActionMap().put("chat-send", new AbstractAction() {
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed(ActionEvent e) {
				sendInput();
			}
		});
		inputArea.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK),
				"chat-newline");
		inputArea.getActionMap().put("chat-newline", new AbstractAction() {
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed(ActionEvent e) {
				inputArea.replaceSelection("\n");
			}
		});
	}

	private void sendInput() {
		if (closed.get()) {
			return;
		}
		if (controller.send(inputArea.getText())) {
			inputArea.setText("");
			inputArea.requestFocusInWindow();
		}
	}

	@Override
	public void onStateChanged(ChatViewState state) {
		runOnEdt(() -> {
			if (!closed.get()) {
				renderState(state);
			}
		});
	}

	private void renderState(ChatViewState state) {
		ChatViewState safeState = state == null ? new ChatViewState(null, false, closed.get()) : state;
		messagesPanel.removeAll();
		for (ChatEntry entry : safeState.entries()) {
			JComponent component = createEntryComponent(entry);
			component.setAlignmentX(Component.LEFT_ALIGNMENT);
			messagesPanel.add(component);
			messagesPanel.add(Box.createVerticalStrut(8));
		}
		messagesPanel.add(Box.createVerticalGlue());
		sendButton.setEnabled(safeState.canSend() && !closed.get());
		cancelButton.setEnabled(safeState.canCancel() && !closed.get());
		streamingLabel.setVisible(safeState.busy() && !closed.get());
		inputArea.setEnabled(!safeState.closed() && !closed.get());
		messagesPanel.revalidate();
		messagesPanel.repaint();
		SwingUtilities.invokeLater(() -> {
			JScrollBar bar = messagesScroll.getVerticalScrollBar();
			bar.setValue(bar.getMaximum());
		});
	}

	private JComponent createEntryComponent(ChatEntry entry) {
		if (entry instanceof ChatEntry.Message message) {
			return createMessageCard(message);
		}
		if (entry instanceof ChatEntry.ToolCard card) {
			return createToolCard(card);
		}
		if (entry instanceof ChatEntry.Error error) {
			return createErrorCard(error);
		}
		return new JLabel();
	}

	private JComponent createMessageCard(ChatEntry.Message message) {
		Color accent = roleColor(message.role());
		JPanel card = createCardBase(accent);
		JPanel header = new JPanel(new BorderLayout(8, 0));
		header.setOpaque(false);
		JLabel roleLabel = new JLabel(roleLabel(message.role()));
		roleLabel.setFont(baseFont().deriveFont(Font.BOLD));
		roleLabel.setForeground(accent);
		header.add(roleLabel, BorderLayout.WEST);
		if (message.streaming()) {
			JLabel generating = new JLabel("gerando...");
			generating.setFont(baseFont().deriveFont(Font.ITALIC));
			generating.setForeground(secondaryTextColor());
			header.add(generating, BorderLayout.EAST);
		}
		card.add(header, BorderLayout.NORTH);

		String body = ChatMarkdownRenderer.toHtml(message.content());
		if (message.streaming()) {
			body = body + "<span style=\"font-weight:bold;\">▌</span>";
		}
		JEditorPane content = new JEditorPane("text/html", wrapHtml(body));
		content.setEditable(false);
		content.setOpaque(false);
		content.setFont(baseFont());
		content.setBorder(BorderFactory.createEmptyBorder());
		content.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
		sizeHtmlPane(content);
		card.add(content, BorderLayout.CENTER);
		return card;
	}

	private JComponent createToolCard(ChatEntry.ToolCard toolCard) {
		Color accent = toolStatusColor(toolCard.status());
		JPanel card = createCardBase(accent);
		JPanel header = new JPanel(new BorderLayout(8, 0));
		header.setOpaque(false);
		JLabel name = new JLabel("Ferramenta: " + toolCard.call().toolName());
		name.setFont(baseFont().deriveFont(Font.BOLD));
		name.setForeground(uiColor("Label.foreground", new Color(0xE6E6E6)));
		JLabel status = new JLabel(toolCard.status().label());
		status.setFont(baseFont().deriveFont(Font.BOLD));
		status.setForeground(accent);
		header.add(name, BorderLayout.WEST);
		header.add(status, BorderLayout.EAST);
		card.add(header, BorderLayout.NORTH);

		StringBuilder text = new StringBuilder();
		if (!toolCard.call().arguments().isEmpty()) {
			text.append("Argumentos: ").append(toolCard.call().arguments()).append('\n');
		}
		if (!toolCard.detail().isBlank()) {
			text.append(toolCard.detail());
		} else if (toolCard.status() == ToolCardStatus.WAITING_APPROVAL) {
			text.append("Aguardando decisão de aprovação...");
		} else if (toolCard.status() == ToolCardStatus.RUNNING) {
			text.append("Executando ferramenta...");
		}
		if (toolCard.durationMs() > 0) {
			text.append("\nDuração: ").append(toolCard.durationMs()).append(" ms");
		}
		JTextArea detail = createDetailArea(text.toString());
		card.add(detail, BorderLayout.CENTER);
		return card;
	}

	private JComponent createErrorCard(ChatEntry.Error error) {
		Color accent = toolStatusColor(ToolCardStatus.FAILURE);
		JPanel card = createCardBase(accent);
		JLabel header = new JLabel("Erro" + (error.code() == null ? "" : " · " + error.code()));
		header.setFont(baseFont().deriveFont(Font.BOLD));
		header.setForeground(accent);
		card.add(header, BorderLayout.NORTH);
		card.add(createDetailArea(error.message().isBlank() ? "Falha sem detalhes" : error.message()),
				BorderLayout.CENTER);
		return card;
	}

	private JPanel createCardBase(Color accent) {
		Color base = uiColor("Panel.background", new Color(0x2B2D30));
		Color background = blend(base, accent, 0.14f);
		Color border = blend(base, accent, 0.5f);
		JPanel card = new JPanel(new BorderLayout(0, 4));
		card.setBackground(background);
		card.setOpaque(true);
		card.setBorder(BorderFactory.createCompoundBorder(
				BorderFactory.createLineBorder(border, 1, true),
				BorderFactory.createEmptyBorder(8, 10, 8, 10)));
		return card;
	}

	private JTextArea createDetailArea(String content) {
		JTextArea area = new JTextArea(content == null ? "" : content);
		area.setEditable(false);
		area.setLineWrap(true);
		area.setWrapStyleWord(true);
		area.setOpaque(false);
		area.setFont(baseFont());
		area.setForeground(uiColor("Label.foreground", new Color(0xE6E6E6)));
		area.setBorder(BorderFactory.createEmptyBorder());
		int lines = Math.max(1, Math.min(8, area.getLineCount()));
		area.setRows(lines);
		int width = contentWidth();
		area.setSize(new Dimension(width, Short.MAX_VALUE));
		Dimension preferred = area.getPreferredSize();
		area.setPreferredSize(new Dimension(width, preferred.height));
		return area;
	}

	private void sizeHtmlPane(JEditorPane pane) {
		int width = contentWidth();
		pane.setSize(new Dimension(width, Short.MAX_VALUE));
		Dimension preferred = pane.getPreferredSize();
		pane.setPreferredSize(new Dimension(width, preferred.height));
	}

	private int contentWidth() {
		int viewportWidth = messagesScroll.getViewport().getWidth();
		if (viewportWidth <= 0) {
			return FALLBACK_CONTENT_WIDTH;
		}
		return Math.max(240, viewportWidth - 48);
	}

	private String wrapHtml(String body) {
		Color foreground = uiColor("Label.foreground", new Color(0xE6E6E6));
		return "<html><body style=\"font-family:sans-serif;font-size:12pt;color:" + toHex(foreground)
				+ ";\">" + body + "</body></html>";
	}

	@Override
	public void close() {
		if (!closed.compareAndSet(false, true)) {
			return;
		}
		controller.removeListener(this);
		controller.close();
		runOnEdt(() -> {
			sendButton.setEnabled(false);
			cancelButton.setEnabled(false);
			streamingLabel.setVisible(false);
			inputArea.setEnabled(false);
		});
	}

	@Override
	public void removeNotify() {
		super.removeNotify();
		close();
	}

	private static void runOnEdt(Runnable action) {
		if (SwingUtilities.isEventDispatchThread()) {
			action.run();
		} else {
			SwingUtilities.invokeLater(action);
		}
	}

	private static String roleLabel(ChatRole role) {
		if (role == null) {
			return "Mensagem";
		}
		return switch (role) {
			case USER -> "Você";
			case ASSISTANT -> "Assistente";
			case SYSTEM -> "Sistema";
			case TOOL -> "Ferramenta";
		};
	}

	private static Color roleColor(ChatRole role) {
		if (role == null) {
			return new Color(0x9A, 0xA0, 0xA6);
		}
		return switch (role) {
			case USER -> new Color(0x4C, 0x9A, 0xFF);
			case ASSISTANT -> new Color(0x4C, 0xC3, 0x8A);
			case SYSTEM -> new Color(0xB0, 0xB6, 0xBE);
			case TOOL -> new Color(0xE5, 0xA5, 0x4B);
		};
	}

	private static Color toolStatusColor(ToolCardStatus status) {
		if (status == null) {
			return new Color(0xB0, 0xB6, 0xBE);
		}
		return switch (status) {
			case WAITING_APPROVAL -> new Color(0xF0, 0xB4, 0x3C);
			case RUNNING -> new Color(0x4C, 0x9A, 0xFF);
			case SUCCESS -> new Color(0x4C, 0xC3, 0x8A);
			case FAILURE -> new Color(0xF0, 0x6A, 0x6A);
		};
	}

	private static Font baseFont() {
		Font font = UIManager.getFont("Label.font");
		return font != null ? font : new Font(Font.SANS_SERIF, Font.PLAIN, 13);
	}

	private static Color uiColor(String key, Color fallback) {
		Color color = UIManager.getColor(key);
		return color == null ? fallback : color;
	}

	private static Color separatorColor() {
		return uiColor("Separator.foreground", blend(uiColor("Panel.background", new Color(0x2B2D30)),
				new Color(0x9A, 0xA0, 0xA6), 0.45f));
	}

	private static Color secondaryTextColor() {
		return uiColor("Label.disabledForeground", blend(uiColor("Label.foreground", new Color(0xE6E6E6)),
				uiColor("Panel.background", new Color(0x2B2D30)), 0.45f));
	}

	private static Color blend(Color base, Color accent, float ratio) {
		float clamped = Math.max(0f, Math.min(1f, ratio));
		int red = Math.round(base.getRed() * (1f - clamped) + accent.getRed() * clamped);
		int green = Math.round(base.getGreen() * (1f - clamped) + accent.getGreen() * clamped);
		int blue = Math.round(base.getBlue() * (1f - clamped) + accent.getBlue() * clamped);
		return new Color(red, green, blue);
	}

	private static String toHex(Color color) {
		return String.format("#%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue());
	}

	public void dispose() {
		close();
	}
}
