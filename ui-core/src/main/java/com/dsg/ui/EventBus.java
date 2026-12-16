package com.dsg.ui;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.controller.AbstractEventListener;

/**
 * Barramento de eventos com listeners mantidos por referência fraca.
 */
public class EventBus {

	private static final Logger log = LoggerFactory.getLogger(EventBus.class);

	private final Map<String, List<WeakReference<AbstractEventListener<?>>>> eventListeners = new HashMap<>();

	public <T> void fireEvent(T event) {
		if (event == null) {
			return;
		}
		fireEvent(event.getClass().getName(), event);
	}

	public <T> void fireEvent(String event, T date) {
		log.trace("####################################");
		log.trace("fire: {} {}", event, eventListeners.containsKey(event));
		List<WeakReference<AbstractEventListener<?>>> listeners;
		synchronized (eventListeners) {
			listeners = eventListeners.get(event);
		}
		if (listeners != null) {
			List<WeakReference<AbstractEventListener<?>>> toRemove = new ArrayList<>();
			List<AbstractEventListener<?>> snapshot = new ArrayList<>();
			synchronized (listeners) {
				for (WeakReference<AbstractEventListener<?>> weakRef : listeners) {
					AbstractEventListener<?> listener = weakRef.get();
					if (listener != null) {
						snapshot.add(listener);
					} else {
						log.warn("Listener foi coletado pelo GC, remova a referência: {}", event);
						toRemove.add(weakRef);
					}
				}
				if (!toRemove.isEmpty()) {
					listeners.removeAll(toRemove);
				}
			}
			synchronized (eventListeners) {
				if (listeners.isEmpty()) {
					eventListeners.remove(event);
				}
			}
			for (AbstractEventListener<?> eventListener : snapshot) {
				log.info("listener {}: {} {}", event, date, eventListener.getClass().getName());
				handleEvent(eventListener, date);
			}
			log.trace("####################################");
		}
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private void handleEvent(AbstractEventListener listener, Object date) {
		listener.handleEvent(date);
	}

	public <T> void registerEvent(Class<T> event, AbstractEventListener<T> eventListener) {
		registerEvent(event.getName(), eventListener);
	}

	public <T> void registerEvent(String event, AbstractEventListener<T> eventListener) {
		if (eventListener == null) {
			return;
		}
		synchronized (eventListeners) {
			List<WeakReference<AbstractEventListener<?>>> listenersForEvent = eventListeners.get(event);
			if (listenersForEvent == null) {
				listenersForEvent = new ArrayList<>();
				eventListeners.put(event, listenersForEvent);
			}
			synchronized (listenersForEvent) {
				listenersForEvent.removeIf(ref -> ref.get() == null);
				listenersForEvent.add(new WeakReference<>(eventListener));
			}
			log.trace(" addEvent: {} {} ", event, listenersForEvent.size());
		}
	}

	public void removeEvent(String event) {
		synchronized (eventListeners) {
			List<WeakReference<AbstractEventListener<?>>> listenersForEvent = eventListeners.remove(event);
			if (listenersForEvent != null) {
				synchronized (listenersForEvent) {
					listenersForEvent.clear();
				}
				log.trace(" removeEvent: {}", event);
			}
		}
	}
}
