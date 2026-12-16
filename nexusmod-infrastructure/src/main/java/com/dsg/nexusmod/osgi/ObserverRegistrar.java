package com.dsg.nexusmod.osgi;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.Observer;
import com.dsg.nexusmod.events.Subscription;

/**
 * Varre instâncias de extensão em busca de métodos {@link Observer}, valida a
 * assinatura e os assina no {@link EventBus} do host com referência fraca ao
 * alvo e tag de plugin para desassinatura no stop/unload.
 */
public class ObserverRegistrar {

	private static final Logger log = LoggerFactory.getLogger(ObserverRegistrar.class);

	private final EventBus eventBus;
	private final Map<String, List<Subscription>> subscriptionsByPlugin = new ConcurrentHashMap<>();

	public ObserverRegistrar(EventBus eventBus) {
		this.eventBus = Objects.requireNonNull(eventBus, "eventBus");
	}

	public void register(String pluginId, Object extension) {
		if (pluginId == null || pluginId.isBlank() || extension == null) {
			return;
		}
		for (Method method : findObserverMethods(extension.getClass())) {
			Observer annotation = method.getAnnotation(Observer.class);
			if (!isValid(method, annotation)) {
				continue;
			}
			try {
				method.setAccessible(true);
			} catch (RuntimeException e) {
				log.warn("Não foi possível acessar observer {}.{} do plugin {}",
						extension.getClass().getName(), method.getName(), pluginId, e);
				continue;
			}
			subscribe(pluginId, extension, method, annotation.async());
		}
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private void subscribe(String pluginId, Object extension, Method method, boolean async) {
		Class<?> eventType = method.getParameterTypes()[0];
		WeakReference<Object> targetRef = new WeakReference<>(extension);
		AtomicReference<Subscription> subscriptionRef = new AtomicReference<>();
		String label = extension.getClass().getName() + "#" + method.getName();
		Consumer<Object> listener = event -> {
			Object target = targetRef.get();
			if (target == null) {
				Subscription current = subscriptionRef.get();
				if (current != null) {
					current.unsubscribe();
				}
				return;
			}
			Runnable delivery = () -> invoke(pluginId, label, target, method, event);
			if (async) {
				Thread.ofVirtual().name("observer-" + pluginId + "-" + method.getName()).start(delivery);
			} else {
				delivery.run();
			}
		};
		Subscription subscription = eventBus.subscribe((Class) eventType, (Consumer) listener);
		subscriptionRef.set(subscription);
		subscriptionsByPlugin.computeIfAbsent(pluginId, key -> new CopyOnWriteArrayList<>()).add(subscription);
		log.debug("Observer registrado: plugin={} método={} evento={} async={}",
				pluginId, label, eventType.getName(), async);
	}

	private boolean isValid(Method method, Observer annotation) {
		if (annotation == null) {
			return false;
		}
		if (Modifier.isStatic(method.getModifiers())) {
			log.warn("Observer ignorado: método estático não é suportado ({}.{})",
					method.getDeclaringClass().getName(), method.getName());
			return false;
		}
		if (method.getParameterCount() != 1) {
			log.warn("Observer ignorado: método deve ter exatamente 1 parâmetro ({}.{} possui {})",
					method.getDeclaringClass().getName(), method.getName(), method.getParameterCount());
			return false;
		}
		return true;
	}

	private List<Method> findObserverMethods(Class<?> type) {
		List<Method> result = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
			for (Method method : current.getDeclaredMethods()) {
				if (method.isSynthetic() || method.isBridge() || !method.isAnnotationPresent(Observer.class)) {
					continue;
				}
				String signature = method.getName() + Arrays.toString(method.getParameterTypes());
				if (seen.add(signature)) {
					result.add(method);
				}
			}
		}
		return result;
	}

	private void invoke(String pluginId, String label, Object target, Method method, Object event) {
		try {
			method.invoke(target, event);
		} catch (InvocationTargetException e) {
			Throwable cause = e.getCause() != null ? e.getCause() : e;
			log.error("Erro no observer {} do plugin {}", label, pluginId, cause);
		} catch (Throwable t) {
			log.error("Erro ao executar observer {} do plugin {}", label, pluginId, t);
		}
	}

	public void unregister(String pluginId) {
		if (pluginId == null) {
			return;
		}
		List<Subscription> subscriptions = subscriptionsByPlugin.remove(pluginId);
		if (subscriptions == null) {
			return;
		}
		for (Subscription subscription : subscriptions) {
			try {
				subscription.unsubscribe();
			} catch (RuntimeException e) {
				log.warn("Erro ao desassinar observer do plugin {}", pluginId, e);
			}
		}
		log.debug("Observers desregistrados do plugin {}: {}", pluginId, subscriptions.size());
	}

	public void unregisterAll() {
		for (String pluginId : new ArrayList<>(subscriptionsByPlugin.keySet())) {
			unregister(pluginId);
		}
	}

	public int subscriptionCount(String pluginId) {
		List<Subscription> subscriptions = subscriptionsByPlugin.get(pluginId);
		return subscriptions == null ? 0 : subscriptions.size();
	}
}
