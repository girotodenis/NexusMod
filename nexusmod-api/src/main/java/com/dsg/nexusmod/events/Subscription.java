package com.dsg.nexusmod.events;

/**
 * Assinatura de evento que pode ser cancelada.
 */
public interface Subscription extends AutoCloseable {

	void unsubscribe();

	@Override
	default void close() {
		unsubscribe();
	}
}
