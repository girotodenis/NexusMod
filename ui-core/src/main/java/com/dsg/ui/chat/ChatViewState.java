package com.dsg.ui.chat;

import java.util.List;
import java.util.Objects;

/**
 * Snapshot imutável do estado do painel de chat entregue aos listeners de UI.
 */
public record ChatViewState(List<ChatEntry> entries, boolean busy, boolean closed) {

	public ChatViewState {
		entries = entries == null ? List.of() : List.copyOf(entries);
	}

	public boolean canSend() {
		return !busy && !closed;
	}

	public boolean canCancel() {
		return busy && !closed;
	}

	public boolean isEmpty() {
		return entries.isEmpty();
	}

	public <T extends ChatEntry> List<T> entriesOf(Class<T> type) {
		Objects.requireNonNull(type, "type");
		return entries.stream().filter(type::isInstance).map(type::cast).toList();
	}
}
