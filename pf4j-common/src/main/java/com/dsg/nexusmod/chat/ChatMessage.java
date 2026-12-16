package com.dsg.nexusmod.chat;

import java.util.List;
import java.util.Objects;

/**
 * Mensagem imutável de uma conversa de chat.
 */
public record ChatMessage(ChatRole role, String content, String toolCallId, List<ToolCall> toolCalls) {

	public ChatMessage {
		Objects.requireNonNull(role, "role");
		content = content == null ? "" : content;
		toolCallId = toolCallId == null || toolCallId.isBlank() ? null : toolCallId;
		toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
	}

	public ChatMessage(ChatRole role, String content, String toolCallId) {
		this(role, content, toolCallId, List.of());
	}

	public ChatMessage(ChatRole role, String content) {
		this(role, content, null, List.of());
	}

	public static ChatMessage system(String content) {
		return new ChatMessage(ChatRole.SYSTEM, content);
	}

	public static ChatMessage user(String content) {
		return new ChatMessage(ChatRole.USER, content);
	}

	public static ChatMessage assistant(String content) {
		return new ChatMessage(ChatRole.ASSISTANT, content);
	}

	public static ChatMessage assistant(String content, List<ToolCall> toolCalls) {
		return new ChatMessage(ChatRole.ASSISTANT, content, null, toolCalls);
	}

	public static ChatMessage tool(String toolCallId, String content) {
		return new ChatMessage(ChatRole.TOOL, content, toolCallId);
	}
}
