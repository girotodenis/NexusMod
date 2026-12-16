package com.dsg.nexusmod.osgi;

import java.util.Locale;

/**
 * Estado de um plugin no host.
 */
public enum PluginState {
	CREATED,
	DISABLED,
	RESOLVED,
	STARTED,
	STOPPED,
	FAILED,
	UNLOADING,
	UNLOADED,
	NOT_LOADED,
	DELETED,
	UNKNOWN;

	public static PluginState from(String value) {
		if (value == null || value.isBlank()) {
			return UNKNOWN;
		}
		String normalized = value.trim().toUpperCase(Locale.ROOT);
		for (PluginState state : values()) {
			if (state.name().equals(normalized)) {
				return state;
			}
		}
		return UNKNOWN;
	}

	public boolean isStarted() {
		return this == STARTED;
	}
}
