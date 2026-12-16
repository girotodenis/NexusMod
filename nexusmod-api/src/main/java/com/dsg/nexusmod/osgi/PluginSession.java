package com.dsg.nexusmod.osgi;

import java.util.Map;
import java.util.Optional;

/**
 * Estado compartilhado entre as telas de um plugin. Criado no carregamento do
 * plugin e descartado no dispose; substitui o uso de campos {@code static}
 * pelos plugins.
 */
public interface PluginSession extends AutoCloseable {

	String pluginId();

	<T> Optional<T> get(String key, Class<T> type);

	Object get(String key);

	void put(String key, Object value);

	Map<String, Object> attributes();

	boolean isClosed();

	@Override
	void close();
}
