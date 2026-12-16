package com.dsg.nexusmod.chat;

import java.util.Objects;

/**
 * Mensagem imutável de uma conversa de chat.
 */
public record ChatMessage(ChatRole role, String content, String toolCallId) {

	public ChatMessage {
		Objects.requireNonNull(role, "role");
		content = content == null ? "" : content;
		toolCallId = toolCallId == null || toolCallId.isBlank() ? null : toolCallId;
	}

	public ChatMessage(ChatRole role, String content) {
		this(role, content, null);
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

	public static ChatMessage tool(String toolCallId, String content) {
		return new ChatMessage(ChatRole.TOOL, content, toolCallId);
	}
}
