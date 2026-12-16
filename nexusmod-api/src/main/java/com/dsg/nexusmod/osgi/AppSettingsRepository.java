package com.dsg.nexusmod.osgi;

import java.util.Optional;

/**
 * Persistência de chaves globais da base.
 */
public interface AppSettingsRepository {

	String get(String key, String defaultValue);

	Optional<String> find(String key);

	void set(String key, String value);
}
