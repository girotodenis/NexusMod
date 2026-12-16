package com.dsg.ui.lifecycle;

import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Despacha os hooks de ciclo de vida anotados com
 * {@code com.dsg.nexusmod.ui.lifecycle.*}. Sem estado estático: cada host
 * instancia seu próprio dispatcher. Os hooks {@code hide} e {@code dispose} são
 * idempotentes.
 */
public final class LifecycleDispatcher {

	private static final Logger log = LoggerFactory.getLogger(LifecycleDispatcher.class);

	private static final class State {
		boolean hidden;
		boolean disposed;
	}

	private final Map<Object, State> states = Collections.synchronizedMap(new WeakHashMap<>());

	public void init(Object target, Object root) {
		if (target == null) {
			return;
		}
		State state = state(target);
		synchronized (states) {
			state.hidden = false;
			state.disposed = false;
		}
		invokeAnnotated(target, com.dsg.nexusmod.ui.lifecycle.OnInit.class, root);
	}

	public void change(Object target, Object root) {
		if (target == null) {
			return;
		}
		State state = state(target);
		synchronized (states) {
			state.hidden = false;
		}
		invokeAnnotated(target, com.dsg.nexusmod.ui.lifecycle.OnChange.class, root);
	}

	public void hide(Object target, Object root) {
		if (target == null) {
			return;
		}
		State state = state(target);
		synchronized (states) {
			if (state.hidden) {
				return;
			}
			state.hidden = true;
		}
		invokeAnnotated(target, com.dsg.nexusmod.ui.lifecycle.OnHide.class, root);
	}

	public void dispose(Object target, Object root) {
		if (target == null) {
			return;
		}
		State state = state(target);
		synchronized (states) {
			if (state.disposed) {
				return;
			}
			state.disposed = true;
		}
		invokeAnnotated(target, com.dsg.nexusmod.ui.lifecycle.OnDispose.class, root);
	}

	private State state(Object target) {
		synchronized (states) {
			return states.computeIfAbsent(target, key -> new State());
		}
	}

	private void invokeAnnotated(Object target, Class<? extends Annotation> annotation, Object root) {
		for (Method method : findAnnotatedMethods(target.getClass(), annotation)) {
			invoke(target, method, root);
		}
	}

	private List<Method> findAnnotatedMethods(Class<?> type, Class<? extends Annotation> annotation) {
		List<Method> result = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
			for (Method method : current.getDeclaredMethods()) {
				if (method.isSynthetic() || method.isBridge() || !method.isAnnotationPresent(annotation)) {
					continue;
				}
				String signature = method.getName() + java.util.Arrays.toString(method.getParameterTypes());
				if (seen.add(signature)) {
					result.add(method);
				}
			}
		}
		return result;
	}

	private void invoke(Object target, Method method, Object root) {
		Class<?>[] parameterTypes = method.getParameterTypes();
		try {
			method.setAccessible(true);
			if (parameterTypes.length == 0) {
				method.invoke(target);
			} else if (parameterTypes.length == 1 && (root == null || parameterTypes[0].isInstance(root))) {
				method.invoke(target, root);
			} else {
				log.warn("Hook de ciclo de vida ignorado por assinatura incompatível: {}.{}",
						target.getClass().getName(), method.getName());
			}
		} catch (InvocationTargetException e) {
			Throwable cause = e.getCause();
			if (cause instanceof RuntimeException runtimeException) {
				throw runtimeException;
			}
			throw new RuntimeException("Erro ao executar hook de ciclo de vida " + method.getName(), cause);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException("Não foi possível executar hook de ciclo de vida " + method.getName(), e);
		}
	}
}
