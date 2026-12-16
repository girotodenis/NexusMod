package com.dsg.nexusmod.chat;

/**
 * Contexto passado a uma ferramenta durante a execução.
 */
public record ToolExecutionContext(String conversationId, ChatCancellation cancellation) {

	public ToolExecutionContext {
		conversationId = conversationId == null ? "" : conversationId;
		cancellation = cancellation == null ? new ChatCancellation() : cancellation;
	}

	public ToolExecutionContext(String conversationId) {
		this(conversationId, new ChatCancellation());
	}

	public static ToolExecutionContext of(String conversationId) {
		return new ToolExecutionContext(conversationId);
	}
}
