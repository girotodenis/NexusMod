package com.dsg.ui;

import com.dsg.nexusmod.controller.AbstractEventListener;
import com.dsg.nexusmod.events.EventBus;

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

	public <T> void fireEvent(String event, T date) {
		eventBus.fireEvent(event, date);
	}

	public <T> void registerEvent(Class<T> event, AbstractEventListener<T> eventListener) {
		eventBus.registerEvent(event, eventListener);
	}

	public <T> void registerEvent(String event, AbstractEventListener<T> eventListener) {
		eventBus.registerEvent(event, eventListener);
	}

	public void removeEvent(String event) {
		eventBus.removeEvent(event);
	}
}
