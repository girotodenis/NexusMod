package com.dsg.ui.settings;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.PluginVersion;

/**
 * Controla a notificação global única de novas versões por plugin/versão,
 * persistindo a última versão notificada em {@code system}.
 */
public class PluginUpdateNotificationTracker {

	public static final String NAMESPACE = "system";
	public static final String KEY_PREFIX = "plugins.update.lastNotified.";

	private static final Logger log = LoggerFactory.getLogger(PluginUpdateNotificationTracker.class);

	private final SettingsService settingsService;
	private final ConcurrentMap<String, String> memory = new ConcurrentHashMap<>();

	public PluginUpdateNotificationTracker(SettingsService settingsService) {
		this.settingsService = settingsService;
	}

	public static String keyFor(String pluginId) {
		return KEY_PREFIX + pluginId;
	}

	public boolean shouldNotify(String pluginId, String version) {
		String safeId = normalize(pluginId);
		String candidate = normalize(version);
		if (safeId == null || candidate == null) {
			return false;
		}
		String last = lastNotified(safeId);
		if (last == null) {
			return true;
		}
		if (last.equals(candidate)) {
			return false;
		}
		Optional<PluginVersion> candidateVersion = PluginVersion.tryParse(candidate);
		Optional<PluginVersion> previousVersion = PluginVersion.tryParse(last);
		if (candidateVersion.isPresent() && previousVersion.isPresent()) {
			return candidateVersion.get().compareTo(previousVersion.get()) > 0;
		}
		return !candidate.equals(last);
	}

	public void markNotified(String pluginId, String version) {
		String safeId = normalize(pluginId);
		String candidate = normalize(version);
		if (safeId == null || candidate == null) {
			return;
		}
		memory.put(safeId, candidate);
		if (settingsService == null) {
			return;
		}
		try {
			settingsService.set(NAMESPACE, keyFor(safeId), candidate);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível persistir a última versão notificada do plugin {}", safeId, ex);
		}
	}

	private String lastNotified(String pluginId) {
		String inMemory = memory.get(pluginId);
		if (inMemory != null) {
			return inMemory;
		}
		if (settingsService == null) {
			return null;
		}
		try {
			String stored = settingsService.get(NAMESPACE, keyFor(pluginId), "");
			return normalize(stored);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível ler a última versão notificada do plugin {}", pluginId, ex);
			return null;
		}
	}

	private static String normalize(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}
}
