package com.dsg.nexusmod.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class ChatProviderTest {

	private static final class FakeChatProvider implements ChatProvider {

		private final List<String> chunks = new ArrayList<>();
		private ChatErrorCode failureCode;
		private String failureMessage;
		private int lastRequestMessageCount;

		@Override
		public String id() {
			return "fake";
		}

		@Override
		public ChatResponse complete(ChatRequest request, ChatStreamListener listener,
				ChatCancellation cancellation) throws ChatProviderException {
			lastRequestMessageCount = request.messages().size();
			if (failureCode != null) {
				ChatError error = ChatError.of(failureCode, failureMessage);
				listener.onEvent(new ChatStreamEvent.Failed(error));
				throw new ChatProviderException(error);
			}
			StringBuilder content = new StringBuilder();
			for (String chunk : chunks) {
				if (cancellation.isCancelled()) {
					throw new ChatProviderException(ChatErrorCode.CANCELLED, "Cancelado pelo usuário");
				}
				content.append(chunk);
				listener.onEvent(new ChatStreamEvent.TextDelta(chunk));
			}
			if (cancellation.isCancelled()) {
				throw new ChatProviderException(ChatErrorCode.CANCELLED, "Cancelado pelo usuário");
			}
			listener.onEvent(new ChatStreamEvent.Completed());
			return ChatResponse.of(content.toString());
		}
	}

	@Test
	void streamingPercorreConversaEAtualizaHistorico() throws Exception {
		FakeChatProvider provider = new FakeChatProvider();
		provider.chunks.addAll(List.of("Ol", "á", "!"));
		ChatHistory history = new ChatHistory();
		history.add(ChatMessage.system("Você é um assistente"));
		history.add(ChatMessage.user("Oi"));

		List<ChatStreamEvent> events = new ArrayList<>();
		ChatCancellation cancellation = new ChatCancellation();
		ChatToolSpec spec = new ChatToolSpec("echo", "Ecoa texto", ToolSchema.empty());
		ChatRequest request = ChatRequest.of(history, List.of(spec));
		ChatResponse response = provider.complete(request, events::add, cancellation);

		assertEquals("fake", provider.id());
		assertEquals(2, provider.lastRequestMessageCount);
		assertEquals(1, request.tools().size());
		assertEquals("Olá!", response.content());
		assertFalse(response.hasToolCalls());
		String streamed = events.stream()
				.filter(ChatStreamEvent.TextDelta.class::isInstance)
				.map(ChatStreamEvent.TextDelta.class::cast)
				.map(ChatStreamEvent.TextDelta::delta)
				.reduce("", String::concat);
		assertEquals("Olá!", streamed);
		assertTrue(events.get(events.size() - 1) instanceof ChatStreamEvent.Completed);

		history.add(response.assistantMessage());
		assertEquals(3, history.size());
		assertEquals(ChatRole.ASSISTANT, history.lastMessage().orElseThrow().role());
		assertEquals(ChatRole.ASSISTANT, response.assistantMessage().role());
		assertThrows(UnsupportedOperationException.class, () -> history.messages().add(ChatMessage.user("x")));
	}

	@Test
	void cancelamentoInterrompeStreamingComErroTipado() {
		FakeChatProvider provider = new FakeChatProvider();
		provider.chunks.addAll(List.of("parte1", "parte2", "parte3"));
		ChatCancellation cancellation = new ChatCancellation();
		List<String> deltas = new ArrayList<>();
		ChatStreamListener listener = event -> {
			if (event instanceof ChatStreamEvent.TextDelta delta) {
				deltas.add(delta.delta());
				if (deltas.size() == 2) {
					cancellation.cancel();
				}
			}
		};

		ChatProviderException error = assertThrows(ChatProviderException.class,
				() -> provider.complete(ChatRequest.of(List.of(ChatMessage.user("oi"))), listener, cancellation));

		assertEquals(ChatErrorCode.CANCELLED, error.code());
		assertTrue(error.error().isCancelled());
		assertTrue(cancellation.isCancelled());
		assertEquals(List.of("parte1", "parte2"), deltas);
	}

	@Test
	void erroDoProviderEhTipado() {
		FakeChatProvider provider = new FakeChatProvider();
		provider.failureCode = ChatErrorCode.PROVIDER_UNAVAILABLE;
		provider.failureMessage = "Sem conexão";
		List<ChatStreamEvent> events = new ArrayList<>();

		ChatProviderException error = assertThrows(ChatProviderException.class,
				() -> provider.complete(ChatRequest.of(List.of(ChatMessage.user("oi"))), events::add));

		assertEquals(ChatErrorCode.PROVIDER_UNAVAILABLE, error.getError().code());
		assertEquals("Sem conexão", error.getError().message());
		assertTrue(events.get(0) instanceof ChatStreamEvent.Failed);
	}

	@Test
	void suporteAStreamingComEventoDeToolCall() {
		ChatTool tool = new ChatTool() {
			@Override
			public String name() {
				return "echo";
			}

			@Override
			public String description() {
				return "Ecoa";
			}

			@Override
			public ToolSchema schema() {
				return ToolSchema.empty();
			}

			@Override
			public ToolResult execute(ToolExecutionContext context, ToolCall call) {
				return ToolResult.success(call, "ok");
			}
		};
		ToolCall call = ToolCall.of("echo", java.util.Map.of("texto", "oi"));
		ChatToolSpec spec = tool.spec();
		ChatResponse response = ChatResponse.of("", List.of(call));
		List<ChatStreamEvent> events = List.of(
				new ChatStreamEvent.ToolCallEvent(call),
				new ChatStreamEvent.Completed());

		assertEquals("echo", spec.name());
		assertTrue(response.hasToolCalls());
		assertEquals(call, ((ChatStreamEvent.ToolCallEvent) events.get(0)).toolCall());
	}

	@Test
	void assistantMessagePreservaToolCallsNoHistorico() {
		ToolCall call = ToolCall.of("echo", java.util.Map.of("texto", "oi"));
		ChatResponse response = ChatResponse.of("vou chamar", java.util.List.of(call));
		ChatMessage message = response.assistantMessage();
		assertEquals(1, message.toolCalls().size());
		assertEquals(call, message.toolCalls().get(0));
		assertEquals(response, ChatResponse.of(message.content(), message.toolCalls()));
	}

}
