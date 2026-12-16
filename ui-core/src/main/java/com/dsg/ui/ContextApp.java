package com.dsg.ui;

import com.dsg.nexusmod.controller.AbstractEventListener;
import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.Subscription;

/**
 * Fachada estática histórica do barramento de eventos.
 *
 * @deprecated use {@link EventBus} injetado pelo host.
 */
@Deprecated
public class ContextApp {

	private static final ContextApp INSTANCE = new ContextApp();

	private final HostEventBus eventBus = new HostEventBus();

	private ContextApp() {
	}

	public static ContextApp getInstance() {
		return INSTANCE;
	}

	static HostEventBus defaultBus() {
		return INSTANCE.eventBus;
	}

	public static EventBus defaultEventBus() {
		return INSTANCE.eventBus;
	}

	public <T> void fireEvent(T date) {
		eventBus.publish(date);
	}

	public <T> Subscription registerEvent(Class<T> event, AbstractEventListener<T> eventListener) {
		return eventBus.subscribe(event, eventListener::handleEvent);
	}
}
