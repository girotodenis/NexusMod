package com.dsg.nexusmod.di;

import java.lang.annotation.Annotation;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import com.dsg.nexusmod.osgi.PluginServices;

/**
 * Container de DI leve (sem framework externo) montado pelo bootstrap.
 * Suporta {@link Service}, {@link Inject}, {@link Provides} e a injeção de
 * {@link PluginServices} nas extensões de plugin.
 */
public final class ApplicationComposer {

	private final Map<Class<?>, Object> instances = new ConcurrentHashMap<>();
	private final List<Class<?>> serviceTypes = new ArrayList<>();
	private final Map<Object, ExtensionState> extensionStates = Collections
			.synchronizedMap(new WeakHashMap<>());
	private final ThreadLocal<PluginServices> activeServices = new ThreadLocal<>();

	private static final class ExtensionState {
		PluginServices services;
		boolean disposed;
	}

	public ApplicationComposer register(Object instance) {
		Objects.requireNonNull(instance, "instance");
		instances.put(instance.getClass(), instance);
		bindInterfaces(instance.getClass(), instance);
		return this;
	}

	private void bindInterfaces(Class<?> type, Object instance) {
		for (Class<?> current = type; current != null; current = current.getSuperclass()) {
			for (Class<?> iface : current.getInterfaces()) {
				instances.putIfAbsent(iface, instance);
				bindInterfaces(iface, instance);
			}
		}
	}

	public <T> ApplicationComposer bind(Class<T> type, T instance) {
		instances.put(Objects.requireNonNull(type, "type"), Objects.requireNonNull(instance, "instance"));
		return this;
	}

	/**
	 * Registra os métodos {@link Provides} declarados em {@code providerSource}.
	 */
	public ApplicationComposer registerProviders(Object providerSource) {
		Objects.requireNonNull(providerSource, "providerSource");
		register(providerSource);
		injectFields(providerSource);
		for (Method method : providerSource.getClass().getDeclaredMethods()) {
			if (!method.isAnnotationPresent(Provides.class)) {
				continue;
			}
			try {
				method.setAccessible(true);
				Object[] args = resolveArguments(method.getParameterTypes());
				Object value = method.invoke(providerSource, args);
				if (value != null) {
					bind((Class<Object>) method.getReturnType(), value);
				}
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException("Falha ao executar @Provides " + method, e);
			}
		}
		return this;
	}

	public <T> ApplicationComposer registerService(Class<T> type) {
		if (!type.isAnnotationPresent(Service.class)) {
			throw new IllegalArgumentException("Classe sem @Service: " + type.getName());
		}
		synchronized (serviceTypes) {
			if (!serviceTypes.contains(type)) {
				serviceTypes.add(type);
			}
		}
		return this;
	}

	@SuppressWarnings("unchecked")
	public <T> T get(Class<T> type) {
		Objects.requireNonNull(type, "type");
		Object direct = instances.get(type);
		if (direct != null) {
			return (T) direct;
		}
		for (Object instance : instances.values()) {
			if (type.isInstance(instance)) {
				return (T) instance;
			}
		}
		List<Class<?>> candidates;
		synchronized (serviceTypes) {
			candidates = new ArrayList<>(serviceTypes);
		}
		for (Class<?> candidate : candidates) {
			if (type.isAssignableFrom(candidate)) {
				Object created = create((Class<Object>) candidate);
				if (type.isInterface() || Modifier.isAbstract(type.getModifiers())) {
					instances.put(type, created);
				}
				return (T) created;
			}
		}
		throw new IllegalStateException("Nenhum binding encontrado para " + type.getName());
	}

	@SuppressWarnings("unchecked")
	private <T> T create(Class<T> type) {
		try {
			Constructor<?> constructor = chooseConstructor(type);
			constructor.setAccessible(true);
			Object[] args = resolveArguments(constructor.getParameterTypes());
			T instance = (T) constructor.newInstance(args);
			instances.putIfAbsent(type, instance);
			bindInterfaces(type, instance);
			injectFields(instance);
			return instance;
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("Falha ao instanciar " + type.getName(), e);
		}
	}

	private Constructor<?> chooseConstructor(Class<?> type) throws NoSuchMethodException {
		for (Constructor<?> constructor : type.getDeclaredConstructors()) {
			if (constructor.isAnnotationPresent(Inject.class)) {
				return constructor;
			}
		}
		Constructor<?>[] constructors = type.getDeclaredConstructors();
		if (constructors.length == 1) {
			return constructors[0];
		}
		return type.getDeclaredConstructor();
	}

	private Object[] resolveArguments(Class<?>[] parameterTypes) {
		Object[] args = new Object[parameterTypes.length];
		for (int i = 0; i < parameterTypes.length; i++) {
			args[i] = get(parameterTypes[i]);
		}
		return args;
	}

	public void injectFields(Object target) {
		if (target == null) {
			return;
		}
		for (Class<?> current = target.getClass(); current != null && current != Object.class; current = current
				.getSuperclass()) {
			for (Field field : current.getDeclaredFields()) {
				if (!field.isAnnotationPresent(Inject.class)) {
					continue;
				}
				try {
					field.setAccessible(true);
					field.set(target, resolveForField(field.getType()));
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException("Falha ao injetar campo " + field, e);
				}
			}
		}
	}

	private Object resolveForField(Class<?> type) {
		Object fromServices = fromServices(type, activeServices.get());
		if (fromServices != null) {
			return fromServices;
		}
		return get(type);
	}

	private static Object fromServices(Class<?> type, PluginServices services) {
		if (services == null) {
			return null;
		}
		if (type.isInstance(services)) {
			return services;
		}
		if (type.isInstance(services.events())) {
			return services.events();
		}
		if (type.isInstance(services.settings())) {
			return services.settings();
		}
		if (type.isInstance(services.install())) {
			return services.install();
		}
		if (type.isInstance(services.environment())) {
			return services.environment();
		}
		if (type.isInstance(services.updates())) {
			return services.updates();
		}
		if (type.isInstance(services.scope())) {
			return services.scope();
		}
		if (type.isInstance(services.pluginSettings())) {
			return services.pluginSettings();
		}
		if (type.isInstance(services.appSettings())) {
			return services.appSettings();
		}
		if (type.isInstance(services.unitOfWork())) {
			return services.unitOfWork();
		}
		return null;
	}

	/**
	 * Injeta campos {@code @Inject} e executa {@code @OnInit} numa extensão de
	 * plugin. {@link PluginServices} fica disponível para a resolução de campos.
	 */
	public void configureExtension(Object extension, PluginServices services) {
		if (extension == null) {
			return;
		}
		ExtensionState state = new ExtensionState();
		state.services = services;
		extensionStates.put(extension, state);
		activeServices.set(services);
		try {
			injectFields(extension);
			invokeLifecycle(extension, com.dsg.nexusmod.ui.lifecycle.OnInit.class, services);
		} finally {
			activeServices.remove();
		}
	}

	public void disposeExtension(Object extension) {
		if (extension == null) {
			return;
		}
		ExtensionState state;
		synchronized (extensionStates) {
			state = extensionStates.remove(extension);
			if (state == null || state.disposed) {
				return;
			}
			state.disposed = true;
		}
		activeServices.set(state.services);
		try {
			invokeLifecycle(extension, com.dsg.nexusmod.ui.lifecycle.OnDispose.class, state.services);
		} finally {
			activeServices.remove();
		}
	}

	private void invokeLifecycle(Object target, Class<? extends Annotation> annotation, PluginServices services) {
		for (Method method : target.getClass().getDeclaredMethods()) {
			if (!method.isAnnotationPresent(annotation) || Modifier.isStatic(method.getModifiers())) {
				continue;
			}
			try {
				method.setAccessible(true);
				if (method.getParameterCount() == 0) {
					method.invoke(target);
				} else if (method.getParameterCount() == 1) {
					Class<?> param = method.getParameterTypes()[0];
					Object argument = param.isInstance(services) ? services : resolveForField(param);
					method.invoke(target, argument);
				}
			} catch (InvocationTargetException e) {
				throw new IllegalStateException("Erro em " + annotation.getSimpleName() + " de " + target.getClass(),
						e.getCause());
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException("Falha ao chamar " + annotation.getSimpleName(), e);
			}
		}
	}
}
