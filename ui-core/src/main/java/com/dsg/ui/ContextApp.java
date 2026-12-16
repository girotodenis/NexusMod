package com.dsg.ui;

import com.dsg.nexusmod.controller.AbstractEventListener;

/**
 * Fachada estática histórica do barramento de eventos.
 *
 * @deprecated use {@link EventBus} injetado pelo host.
 */
@Deprecated
public class ContextApp {

	private static final ContextApp INSTANCE = new ContextApp();

	private final EventBus eventBus = new EventBus();

	private ContextApp() {
	}

	public static ContextApp getInstance() {
		return INSTANCE;
	}

	static EventBus defaultBus() {
		return INSTANCE.eventBus;
	}

	public <T> void fireEvent(T date) {
		eventBus.fireEvent(date);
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
