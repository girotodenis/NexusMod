package com.dsg.nexusmod.chat;

import java.util.Objects;

/**
 * Eventos incrementais produzidos durante o streaming de uma resposta.
 */
public sealed interface ChatStreamEvent
		permits ChatStreamEvent.TextDelta, ChatStreamEvent.ToolCallEvent,
				ChatStreamEvent.Completed, ChatStreamEvent.Failed {

	record TextDelta(String delta) implements ChatStreamEvent {
		public TextDelta {
			delta = delta == null ? "" : delta;
		}
	}

	record ToolCallEvent(ToolCall toolCall) implements ChatStreamEvent {
		public ToolCallEvent {
			Objects.requireNonNull(toolCall, "toolCall");
		}
	}

	record Completed() implements ChatStreamEvent {
	}

	record Failed(ChatError error) implements ChatStreamEvent {
		public Failed {
			Objects.requireNonNull(error, "error");
		}
	}
}
