package com.dsg.nexusmod.updates;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mantém o estado publicado de atualizações e notifica os listeners
 * registrados.
 */
public class PluginUpdateNotifier {

	private static final Logger log = LoggerFactory.getLogger(PluginUpdateNotifier.class);

	private final ConcurrentHashMap<String, PluginUpdateStatus> statuses = new ConcurrentHashMap<>();
	private final CopyOnWriteArrayList<Consumer<PluginUpdateStatus>> listeners = new CopyOnWriteArrayList<>();
	private final Object statusLock = new Object();

	public PluginUpdateStatus statusOf(String pluginId) {
		return pluginId == null ? null : statuses.get(pluginId);
	}

	public Map<String, PluginUpdateStatus> statuses() {
		return Map.copyOf(statuses);
	}

	public void addListener(Consumer<PluginUpdateStatus> listener) {
		if (listener != null) {
			listeners.add(listener);
		}
	}

	public void removeListener(Consumer<PluginUpdateStatus> listener) {
		if (listener != null) {
			listeners.remove(listener);
		}
	}

	public void clear() {
		synchronized (statusLock) {
			statuses.clear();
		}
	}

	public void publishStatus(PluginUpdateStatus status) {
		synchronized (statusLock) {
			statuses.put(status.pluginId(), status);
		}
		notifyListeners(status);
	}

	public void publishCatalogStatuses(Map<String, PluginUpdateStatus> computed) {
		List<PluginUpdateStatus> changed = new ArrayList<>();
		synchronized (statusLock) {
			statuses.keySet().removeIf(pluginId -> !computed.containsKey(pluginId));
			for (Map.Entry<String, PluginUpdateStatus> entry : computed.entrySet()) {
				statuses.put(entry.getKey(), entry.getValue());
				changed.add(entry.getValue());
			}
		}
		changed.forEach(this::notifyListeners);
	}

	private void notifyListeners(PluginUpdateStatus status) {
		for (Consumer<PluginUpdateStatus> listener : listeners) {
			try {
				listener.accept(status);
			} catch (RuntimeException ex) {
				log.warn("Listener de atualização de plugins lançou exceção", ex);
			}
		}
	}
}
