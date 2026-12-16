package com.dsg.nexusmod.chat;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Sinal de cancelamento cooperativo para streaming e execução de ferramentas.
 */
public final class ChatCancellation {

	private final AtomicBoolean cancelled = new AtomicBoolean(false);

	public void cancel() {
		cancelled.set(true);
	}

	public boolean isCancelled() {
		return cancelled.get();
	}
}
