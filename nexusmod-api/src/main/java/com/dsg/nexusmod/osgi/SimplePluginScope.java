package com.dsg.nexusmod.osgi;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Implementação em memória de {@link PluginScope} usada no host e em testes.
 */
public final class SimplePluginScope implements PluginScope {

	private final ScopeSession session;

	public SimplePluginScope(String pluginId) {
		this.session = new ScopeSession(pluginId == null ? "" : pluginId);
	}

	@Override
	public PluginSession session() {
		return session;
	}

	@Override
	public void close() {
		session.close();
	}

	private static final class ScopeSession implements PluginSession {

		private final String pluginId;
		private final Map<String, Object> attributes = new ConcurrentHashMap<>();
		private final AtomicBoolean closed = new AtomicBoolean();

		private ScopeSession(String pluginId) {
			this.pluginId = pluginId;
		}

		@Override
		public String pluginId() {
			return pluginId;
		}

		@Override
		public <T> Optional<T> get(String key, Class<T> type) {
			if (key == null || type == null) {
				return Optional.empty();
			}
			Object value = attributes.get(key);
			return type.isInstance(value) ? Optional.of(type.cast(value)) : Optional.empty();
		}

		@Override
		public Object get(String key) {
			return key == null ? null : attributes.get(key);
		}

		@Override
		public void put(String key, Object value) {
			if (closed.get()) {
				throw new IllegalStateException("Sessão do plugin '" + pluginId + "' já foi encerrada");
			}
			if (key == null) {
				return;
			}
			if (value == null) {
				attributes.remove(key);
			} else {
				attributes.put(key, value);
			}
		}

		@Override
		public Map<String, Object> attributes() {
			return Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
		}

		@Override
		public boolean isClosed() {
			return closed.get();
		}

		@Override
		public void close() {
			if (closed.compareAndSet(false, true)) {
				attributes.clear();
			}
		}
	}
}
