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

import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.ui.OnChange;
import com.dsg.nexusmod.ui.OnDispose;
import com.dsg.nexusmod.ui.OnHide;
import com.dsg.nexusmod.ui.OnInit;

/**
 * Despacha os hooks de ciclo de vida priorizando as anotações
 * {@code com.dsg.nexusmod.ui.lifecycle.*}; as interfaces históricas continuam
 * sendo usadas como fallback. Os hooks {@code hide} e {@code dispose} são
 * idempotentes: chamadas repetidas consecutivas não reexecutam o hook.
 */
public final class LifecycleDispatcher {

	private static final Logger log = LoggerFactory.getLogger(LifecycleDispatcher.class);

	private static final class State {
		boolean hidden;
		boolean disposed;
	}

	private static final Map<Object, State> STATES = Collections.synchronizedMap(new WeakHashMap<>());

	private LifecycleDispatcher() {
	}

	public static void init(Object target, Object root) {
		if (target == null) {
			return;
		}
		State state = state(target);
		synchronized (STATES) {
			state.hidden = false;
			state.disposed = false;
		}
		if (!invokeAnnotated(target, com.dsg.nexusmod.ui.lifecycle.OnInit.class, root)
				&& target instanceof OnInit handler) {
			handler.onInit(root instanceof ControllerRoot legacy ? legacy : null);
		}
	}

	public static void change(Object target, Object root) {
		if (target == null) {
			return;
		}
		State state = state(target);
		synchronized (STATES) {
			state.hidden = false;
		}
		if (!invokeAnnotated(target, com.dsg.nexusmod.ui.lifecycle.OnChange.class, root)
				&& target instanceof OnChange handler) {
			handler.onChage(root instanceof ControllerRoot legacy ? legacy : null);
		}
	}

	public static void hide(Object target, Object root) {
		if (target == null) {
			return;
		}
		State state = state(target);
		synchronized (STATES) {
			if (state.hidden) {
				return;
			}
			state.hidden = true;
		}
		if (!invokeAnnotated(target, com.dsg.nexusmod.ui.lifecycle.OnHide.class, root)
				&& target instanceof OnHide handler) {
			handler.onHide();
		}
	}

	public static void dispose(Object target, Object root) {
		if (target == null) {
			return;
		}
		State state = state(target);
		synchronized (STATES) {
			if (state.disposed) {
				return;
			}
			state.disposed = true;
		}
		if (!invokeAnnotated(target, com.dsg.nexusmod.ui.lifecycle.OnDispose.class, root)
				&& target instanceof OnDispose handler) {
			handler.onDispose();
		}
	}

	private static State state(Object target) {
		synchronized (STATES) {
			return STATES.computeIfAbsent(target, key -> new State());
		}
	}

	private static boolean invokeAnnotated(Object target, Class<? extends Annotation> annotation, Object root) {
		List<Method> methods = findAnnotatedMethods(target.getClass(), annotation);
		if (methods.isEmpty()) {
			return false;
		}
		for (Method method : methods) {
			invoke(target, method, root);
		}
		return true;
	}

	private static List<Method> findAnnotatedMethods(Class<?> type, Class<? extends Annotation> annotation) {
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

	private static void invoke(Object target, Method method, Object root) {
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
