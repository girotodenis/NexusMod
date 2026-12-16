package com.dsg.ui.chat;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Map;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import com.dsg.nexusmod.chat.ChatError;
import com.dsg.nexusmod.chat.ChatProvider;
import com.dsg.nexusmod.chat.ChatProviderException;
import com.dsg.nexusmod.chat.ChatResponse;
import com.dsg.nexusmod.chat.ChatStreamEvent;
import com.dsg.nexusmod.chat.ChatTool;
import com.dsg.nexusmod.chat.ChatToolRegistry;
import com.dsg.nexusmod.chat.ToolCall;
import com.dsg.nexusmod.chat.ToolExecutionContext;
import com.dsg.nexusmod.chat.ToolResult;
import com.dsg.nexusmod.chat.ToolSchema;
import com.formdev.flatlaf.FlatDarkLaf;

/**
 * Demo isolado para roteiro manual do ChatPanel. Execute esta classe com um
 * display disponível (por exemplo pela IDE ou com o classpath de teste do
 * módulo ui-core).
 */
public final class ChatPanelManualDemo {

	private ChatPanelManualDemo() {
	}

	public static void main(String[] args) throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			try {
				UIManager.setLookAndFeel(new FlatDarkLaf());
			} catch (Exception ignored) {
			}
			ChatToolRegistry registry = new ChatToolRegistry();
			registry.register(new ChatTool() {
				@Override
				public String name() {
					return "demo_status";
				}

				@Override
				public String description() {
					return "Ferramenta de demonstração que exige aprovação";
				}

				@Override
				public ToolSchema schema() {
					return ToolSchema.empty();
				}

				@Override
				public boolean requiresApproval() {
					return true;
				}

				@Override
				public ToolResult execute(ToolExecutionContext context, ToolCall call) {
					return ToolResult.success(call, "Ferramenta executada com sucesso");
				}
			});
			DemoProvider provider = new DemoProvider();
			ChatPanel panel = new ChatPanel(provider, registry, new ApprovalDialogHandler());
			JFrame frame = new JFrame("ChatPanel — demo manual (Fase 03)");
			frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
			frame.setLayout(new BorderLayout());
			frame.add(panel, BorderLayout.CENTER);
			frame.setPreferredSize(new Dimension(760, 620));
			frame.addWindowListener(new WindowAdapter() {
				@Override
				public void windowClosed(WindowEvent e) {
					panel.close();
				}
			});
			frame.pack();
			frame.setLocationRelativeTo(null);
			frame.setVisible(true);
		});
	}

	private static final class DemoProvider implements ChatProvider {

		@Override
		public ChatResponse complete(com.dsg.nexusmod.chat.ChatRequest request,
				com.dsg.nexusmod.chat.ChatStreamListener listener,
				com.dsg.nexusmod.chat.ChatCancellation cancellation) throws ChatProviderException {
			String last = request.messages().stream()
					.filter(message -> message.role() == com.dsg.nexusmod.chat.ChatRole.USER)
					.reduce((first, second) -> second)
					.map(com.dsg.nexusmod.chat.ChatMessage::content)
					.orElse("");
			boolean hasToolResult = request.messages().stream()
					.anyMatch(message -> message.role() == com.dsg.nexusmod.chat.ChatRole.TOOL);
			if (!hasToolResult && last.toLowerCase().contains("ferramenta")) {
				ToolCall call = new ToolCall("call-demo", "demo_status", Map.of());
				listener.onEvent(new ChatStreamEvent.ToolCallEvent(call));
				return ChatResponse.of("Vou chamar a ferramenta de demonstração.", java.util.List.of(call));
			}
			try {
				StringBuilder response = new StringBuilder();
				for (String chunk : new String[] { "Resposta de **demonstração**.\n\n", "```java\n",
						"System.out.println(\"olá\");\n", "```" }) {
					if (cancellation.isCancelled()) {
						throw new ChatProviderException(ChatError.cancelled());
					}
					listener.onEvent(new ChatStreamEvent.TextDelta(chunk));
					response.append(chunk);
					Thread.sleep(120L);
				}
				return ChatResponse.of(response.toString());
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new ChatProviderException(ChatError.cancelled());
			}
		}
	}
}
