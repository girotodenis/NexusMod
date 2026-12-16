package com.dsg.ui.chat;

import java.util.Objects;

import com.dsg.nexusmod.chat.ChatErrorCode;
import com.dsg.nexusmod.chat.ChatRole;
import com.dsg.nexusmod.chat.ToolCall;

/**
 * Entrada exibida no histórico visual do painel de chat.
 */
public sealed interface ChatEntry permits ChatEntry.Message, ChatEntry.ToolCard, ChatEntry.Error {

	String id();

	record Message(String id, ChatRole role, String content, String toolCallId, boolean streaming)
			implements ChatEntry {

		public Message {
			Objects.requireNonNull(id, "id");
			Objects.requireNonNull(role, "role");
			content = content == null ? "" : content;
			toolCallId = toolCallId == null || toolCallId.isBlank() ? null : toolCallId;
		}

		public Message withContent(String newContent, boolean newStreaming) {
			return new Message(id, role, newContent, toolCallId, newStreaming);
		}
	}

	record ToolCard(String id, ToolCall call, ToolCardStatus status, String detail, long durationMs)
			implements ChatEntry {

		public ToolCard {
			Objects.requireNonNull(id, "id");
			Objects.requireNonNull(call, "call");
			Objects.requireNonNull(status, "status");
			detail = detail == null ? "" : detail;
			durationMs = Math.max(0L, durationMs);
		}

		public ToolCard withState(ToolCardStatus newStatus, String newDetail, long newDurationMs) {
			return new ToolCard(id, call, newStatus, newDetail, newDurationMs);
		}
	}

	record Error(String id, ChatErrorCode code, String message) implements ChatEntry {

		public Error {
			Objects.requireNonNull(id, "id");
			code = code == null ? ChatErrorCode.UNKNOWN : code;
			message = message == null ? "" : message;
		}
	}
}
