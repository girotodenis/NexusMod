package com.dsg.nexusmod.osgi;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Registro de handlers para pontos de extensão do host. Substitui o
 * {@code registerPluginOrder} do bootstrap: novos pontos de extensão são
 * adicionados por configuração, sem editar o {@code Main}.
 */
public final class ExtensionPointRegistry {

	private record Entry<T>(Class<T> type, BiConsumer<T, Plugin> onLoad, BiConsumer<T, Plugin> onUnload) {
	}

	private final Map<Class<?>, Entry<?>> entries = new LinkedHashMap<>();

	public <T> ExtensionPointRegistry register(Class<T> type, BiConsumer<T, Plugin> handler) {
		Objects.requireNonNull(type, "type");
		Entry<?> current = entries.get(type);
		BiConsumer<T, Plugin> unload = current == null ? null : castConsumer(current.onUnload());
		entries.put(type, new Entry<>(type, handler, unload));
		return this;
	}

	public <T> ExtensionPointRegistry registerUnload(Class<T> type, BiConsumer<T, Plugin> handler) {
		Objects.requireNonNull(type, "type");
		Entry<?> current = entries.get(type);
		BiConsumer<T, Plugin> load = current == null ? null : castConsumer(current.onLoad());
		entries.put(type, new Entry<>(type, load, handler));
		return this;
	}

	public Set<Class<?>> types() {
		return Set.copyOf(entries.keySet());
	}

	@SuppressWarnings("unchecked")
	public void load(Class<?> type, Object extension, Plugin plugin) {
		Entry<Object> entry = (Entry<Object>) entries.get(type);
		if (entry == null || entry.onLoad() == null) {
			return;
		}
		try {
			entry.onLoad().accept(extension, plugin);
		} catch (RuntimeException e) {
			throw e;
		}
	}

	public void unload(Class<?> type, Object extension, Plugin plugin) {
		List<Entry<?>> targets = new ArrayList<>();
		for (Entry<?> entry : entries.values()) {
			if (entry.type().isAssignableFrom(type)) {
				targets.add(entry);
			}
		}
		for (Entry<?> entry : targets) {
			unloadEntry(entry, extension, plugin);
		}
	}

	@SuppressWarnings("unchecked")
	public void unloadAll(Object extension, Plugin plugin) {
		if (extension == null) {
			return;
		}
		for (Entry<?> entry : entries.values()) {
			if (entry.type().isInstance(extension)) {
				unloadEntry((Entry<Object>) entry, extension, plugin);
			}
		}
	}

	@SuppressWarnings("unchecked")
	private void unloadEntry(Entry<?> entry, Object extension, Plugin plugin) {
		BiConsumer<Object, Plugin> onUnload = (BiConsumer<Object, Plugin>) entry.onUnload();
		if (onUnload == null) {
			return;
		}
		try {
			onUnload.accept(extension, plugin);
		} catch (RuntimeException e) {
			// Um erro em um handler de unload não deve impedir os demais.
		}
	}

	@SuppressWarnings("unchecked")
	private static <T> BiConsumer<T, Plugin> castConsumer(BiConsumer<?, Plugin> consumer) {
		return (BiConsumer<T, Plugin>) consumer;
	}
}
