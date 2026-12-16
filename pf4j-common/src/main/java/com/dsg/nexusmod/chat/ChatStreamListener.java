package com.dsg.nexusmod.chat;

/**
 * Recebe eventos incrementais de streaming do provider.
 */
@FunctionalInterface
public interface ChatStreamListener {

	void onEvent(ChatStreamEvent event);

	static ChatStreamListener noop() {
		return event -> {
		};
	}
}
