package com.dsg.nexusmod.chat;

import java.util.List;

/**
 * Resposta final de uma chamada ao provedor de chat.
 */
public record ChatResponse(String content, List<ToolCall> toolCalls) {

	public ChatResponse {
		content = content == null ? "" : content;
		toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
	}

	public ChatResponse(String content) {
		this(content, List.of());
	}

	public static ChatResponse of(String content) {
		return new ChatResponse(content);
	}

	public static ChatResponse of(String content, List<ToolCall> toolCalls) {
		return new ChatResponse(content, toolCalls);
	}

	public ChatMessage assistantMessage() {
		return ChatMessage.assistant(content, toolCalls);
	}

	public boolean hasToolCalls() {
		return !toolCalls.isEmpty();
	}
}
