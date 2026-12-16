package com.dsg.nexusmod.settings;

import java.util.Optional;

import com.dsg.nexusmod.osgi.AppSettingsRepository;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * Chaves globais da base persistidas no namespace {@code system}.
 */
public class SqliteAppSettingsRepository implements AppSettingsRepository {

	static final String SYSTEM_NS = "system";

	private final SettingsService settingsService;

	public SqliteAppSettingsRepository(SettingsService settingsService) {
		this.settingsService = settingsService;
	}

	@Override
	public String get(String key, String defaultValue) {
		return settingsService.get(SYSTEM_NS, key, defaultValue);
	}

	@Override
	public Optional<String> find(String key) {
		String value = settingsService.get(SYSTEM_NS, key, null);
		return value == null ? Optional.empty() : Optional.of(value);
	}

	@Override
	public void set(String key, String value) {
		settingsService.set(SYSTEM_NS, key, value);
	}
}
