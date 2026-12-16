package com.dsg.nexusmod.chat;

import java.util.Objects;

/**
 * Pedido de aprovação para executar uma ferramenta sensível.
 */
public record ToolApprovalRequest(String conversationId, ChatToolSpec tool, ToolCall call) {

	public ToolApprovalRequest {
		conversationId = conversationId == null ? "" : conversationId;
		Objects.requireNonNull(tool, "tool");
		Objects.requireNonNull(call, "call");
	}

	public static ToolApprovalRequest of(String conversationId, ChatTool tool, ToolCall call) {
		Objects.requireNonNull(tool, "tool");
		return new ToolApprovalRequest(conversationId, ChatToolSpec.of(tool), call);
	}
}
