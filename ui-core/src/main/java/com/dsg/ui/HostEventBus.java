package com.dsg.ui;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.Subscription;

/**
 * Implementação padrão do {@link EventBus} do host. Mantém listeners ativos
 * por assinatura e isola exceções por listener.
 */
public class HostEventBus implements EventBus {

	private static final Logger log = LoggerFactory.getLogger(HostEventBus.class);

	private final Map<String, CopyOnWriteArrayList<SubscriptionImpl>> subscriptions = new ConcurrentHashMap<>();

	@Override
	public <T> Subscription subscribe(Class<T> eventType, Consumer<T> listener) {
		if (eventType == null) {
			throw new IllegalArgumentException("eventType não pode ser nulo");
		}
		if (listener == null) {
			throw new IllegalArgumentException("listener não pode ser nulo");
		}
		Consumer<Object> consumer = event -> {
			if (!eventType.isInstance(event)) {
				log.warn("Evento {} ignorado pelo listener de {}", event == null ? "null" : event.getClass().getName(),
						eventType.getName());
				return;
			}
			listener.accept(eventType.cast(event));
		};
		return subscribeKey(eventType.getName(), consumer);
	}

	@Override
	public <T> void publish(T event) {
		if (event == null) {
			return;
		}
		publishKey(event.getClass().getName(), event);
	}

	private Subscription subscribeKey(String key, Consumer<Object> consumer) {
		SubscriptionImpl subscription = new SubscriptionImpl(key, consumer);
		subscriptions.computeIfAbsent(key, k -> new CopyOnWriteArrayList<>()).add(subscription);
		return subscription;
	}

	private void publishKey(String key, Object data) {
		if (key == null) {
			return;
		}
		CopyOnWriteArrayList<SubscriptionImpl> list = subscriptions.get(key);
		if (list == null || list.isEmpty()) {
			return;
		}
		for (SubscriptionImpl subscription : list) {
			if (subscription.isClosed()) {
				continue;
			}
			try {
				subscription.consumer.accept(data);
			} catch (Throwable t) {
				log.error("Erro ao entregar evento '{}' para listener {}", key,
						subscription.consumer.getClass().getName(), t);
			}
		}
	}

	private final class SubscriptionImpl implements Subscription {

		private final String key;
		private final Consumer<Object> consumer;
		private final AtomicBoolean closed = new AtomicBoolean();

		private SubscriptionImpl(String key, Consumer<Object> consumer) {
			this.key = key;
			this.consumer = consumer;
		}

		@Override
		public void unsubscribe() {
			if (!closed.compareAndSet(false, true)) {
				return;
			}
			CopyOnWriteArrayList<SubscriptionImpl> list = subscriptions.get(key);
			if (list != null) {
				list.remove(this);
				if (list.isEmpty()) {
					subscriptions.remove(key, list);
				}
			}
		}

		private boolean isClosed() {
			return closed.get();
		}
	}
}
