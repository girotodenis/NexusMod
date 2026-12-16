package com.dsg.nexusmod.chat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Histórico de conversa thread-safe com mensagens imutáveis.
 */
public class ChatHistory {

	private final List<ChatMessage> messages = new ArrayList<>();

	public ChatHistory() {
	}

	public ChatHistory(Collection<ChatMessage> initialMessages) {
		if (initialMessages != null) {
			initialMessages.forEach(this::add);
		}
	}

	public synchronized void add(ChatMessage message) {
		messages.add(Objects.requireNonNull(message, "message"));
	}

	public synchronized void addAll(Collection<ChatMessage> newMessages) {
		if (newMessages == null) {
			return;
		}
		newMessages.forEach(this::add);
	}

	public synchronized List<ChatMessage> messages() {
		return Collections.unmodifiableList(new ArrayList<>(messages));
	}

	public synchronized Optional<ChatMessage> lastMessage() {
		if (messages.isEmpty()) {
			return Optional.empty();
		}
		return Optional.of(messages.get(messages.size() - 1));
	}

	public synchronized int size() {
		return messages.size();
	}

	public synchronized boolean isEmpty() {
		return messages.isEmpty();
	}

	public synchronized void clear() {
		messages.clear();
	}
}
