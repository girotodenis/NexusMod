package com.dsg.nexusmod.chat;

import java.util.List;
import java.util.Objects;

/**
 * Requisição enviada ao provedor com o histórico e as ferramentas disponíveis.
 */
public record ChatRequest(List<ChatMessage> messages, List<ChatToolSpec> tools) {

	public ChatRequest {
		Objects.requireNonNull(messages, "messages");
		messages = List.copyOf(messages);
		tools = tools == null ? List.of() : List.copyOf(tools);
	}

	public ChatRequest(List<ChatMessage> messages) {
		this(messages, List.of());
	}

	public static ChatRequest of(List<ChatMessage> messages) {
		return new ChatRequest(messages);
	}

	public static ChatRequest of(ChatHistory history, List<ChatToolSpec> tools) {
		Objects.requireNonNull(history, "history");
		return new ChatRequest(history.messages(), tools);
	}
}
