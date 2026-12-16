package com.dsg.nexusmod.events;

import java.util.function.Consumer;

/**
 * Barramento de eventos tipado, sem dependências de UI ou persistência.
 */
public interface EventBus {

	<T> Subscription subscribe(Class<T> eventType, Consumer<T> listener);

	<T> void publish(T event);
}
