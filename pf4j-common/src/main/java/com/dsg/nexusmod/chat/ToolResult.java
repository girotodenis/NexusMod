package com.dsg.nexusmod.chat;

import java.util.Objects;

/**
 * Resultado tipado de uma chamada a ferramenta.
 */
public record ToolResult(
		String toolCallId,
		String toolName,
		ToolResultStatus status,
		String output,
		ToolErrorCode errorCode,
		String errorMessage,
		boolean truncated,
		long durationMs) {

	public ToolResult {
		Objects.requireNonNull(status, "status");
		toolCallId = toolCallId == null ? "" : toolCallId;
		toolName = toolName == null ? "" : toolName;
		output = output == null ? "" : output;
		errorMessage = errorMessage == null ? "" : errorMessage;
		durationMs = Math.max(0L, durationMs);
	}

	public static ToolResult success(ToolCall call, String output) {
		Objects.requireNonNull(call, "call");
		return new ToolResult(call.id(), call.toolName(), ToolResultStatus.SUCCESS,
				output, null, "", false, 0L);
	}

	public static ToolResult error(ToolCall call, ToolErrorCode errorCode, String message) {
		Objects.requireNonNull(call, "call");
		return new ToolResult(call.id(), call.toolName(), ToolResultStatus.ERROR,
				"", errorCode == null ? ToolErrorCode.UNKNOWN : errorCode,
				message, false, 0L);
	}

	public static ToolResult timeout(ToolCall call) {
		Objects.requireNonNull(call, "call");
		return new ToolResult(call.id(), call.toolName(), ToolResultStatus.TIMEOUT,
				"", ToolErrorCode.TIMEOUT, "Tempo limite excedido na execução da ferramenta",
				false, 0L);
	}

	public static ToolResult cancelled(ToolCall call) {
		Objects.requireNonNull(call, "call");
		return new ToolResult(call.id(), call.toolName(), ToolResultStatus.CANCELLED,
				"", ToolErrorCode.CANCELLED, "Execução da ferramenta cancelada", false, 0L);
	}

	public static ToolResult rejected(ToolCall call, String reason) {
		Objects.requireNonNull(call, "call");
		return new ToolResult(call.id(), call.toolName(), ToolResultStatus.REJECTED,
				"", ToolErrorCode.APPROVAL_DENIED,
				reason == null || reason.isBlank() ? "Aprovação negada" : reason,
				false, 0L);
	}

	public static ToolResult approvalCancelled(ToolCall call, String reason) {
		Objects.requireNonNull(call, "call");
		return new ToolResult(call.id(), call.toolName(), ToolResultStatus.CANCELLED,
				"", ToolErrorCode.APPROVAL_CANCELLED,
				reason == null || reason.isBlank() ? "Aprovação cancelada" : reason,
				false, 0L);
	}

	public boolean isSuccess() {
		return status == ToolResultStatus.SUCCESS;
	}

	public ToolResult withOutput(String newOutput, boolean newTruncated) {
		return new ToolResult(toolCallId, toolName, status, newOutput, errorCode,
				errorMessage, newTruncated, durationMs);
	}

	public ToolResult withDuration(long newDurationMs) {
		return new ToolResult(toolCallId, toolName, status, output, errorCode,
				errorMessage, truncated, newDurationMs);
	}
}
