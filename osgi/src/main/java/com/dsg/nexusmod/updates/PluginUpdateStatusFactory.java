package com.dsg.nexusmod.updates;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.AppInfo;
import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.Plugin;

/**
 * Monta {@link PluginUpdateStatus} a partir do catálogo, da versão instalada e
 * dos backups disponíveis.
 */
public class PluginUpdateStatusFactory {

	private static final Logger log = LoggerFactory.getLogger(PluginUpdateStatusFactory.class);

	private final PluginBackupStore backupStore;
	private final PluginUpdateSettings settings;

	public PluginUpdateStatusFactory(PluginBackupStore backupStore, PluginUpdateSettings settings) {
		this.backupStore = backupStore;
		this.settings = settings;
	}

	public PluginUpdateStatus buildStatus(String pluginId, String installedVersion, PluginRelease release,
			Instant lastCheckedAt) {
		List<String> rollback = safeRollbackVersions(pluginId).stream()
				.filter(version -> !version.equals(installedVersion))
				.toList();
		boolean updateAvailable = isUpdateAvailable(release, installedVersion);
		return new PluginUpdateStatus(
				pluginId,
				installedVersion,
				release == null ? null : release.version(),
				updateAvailable,
				!rollback.isEmpty(),
				rollback,
				release,
				lastCheckedAt,
				null);
	}

	public static PluginUpdateStatus buildCatalogOnlyStatus(PluginRelease release, Instant lastCheckedAt) {
		return new PluginUpdateStatus(
				release.pluginId(),
				null,
				release.version(),
				false,
				false,
				List.of(),
				release,
				lastCheckedAt,
				null);
	}

	public static boolean isUpdateAvailable(PluginRelease release, String installedVersion) {
		if (release == null) {
			return false;
		}
		Optional<PluginVersion> installed = PluginVersion.tryParse(installedVersion);
		Optional<PluginVersion> latest = PluginVersion.tryParse(release.version());
		if (installed.isEmpty() || latest.isEmpty()) {
			return false;
		}
		if (latest.get().compareTo(installed.get()) <= 0) {
			return false;
		}
		return isAppCompatible(release);
	}

	public static boolean isAppCompatible(PluginRelease release) {
		if (release == null) {
			return false;
		}
		String minAppVersion = release.minAppVersion() == null || release.minAppVersion().isBlank()
				? "0.0.0"
				: release.minAppVersion();
		Optional<PluginVersion> minApp = PluginVersion.tryParse(minAppVersion);
		Optional<PluginVersion> app = PluginVersion.tryParse(AppInfo.VERSION);
		if (minApp.isEmpty() || app.isEmpty()) {
			return false;
		}
		return minApp.get().compareTo(app.get()) <= 0;
	}

	public Instant effectiveCheckedAt(Instant lastCheckedAt) {
		if (lastCheckedAt != null) {
			return lastCheckedAt;
		}
		try {
			return settings.lastCheckedAt().orElse(null);
		} catch (RuntimeException ex) {
			return null;
		}
	}

	public List<String> safeRollbackVersions(String pluginId) {
		try {
			return backupStore.versions(pluginId);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível listar backups do plugin {}: {}", pluginId, ex.getMessage());
			return List.of();
		}
	}

	public static String currentInstalledVersion(OSGiFramework osgiService, String pluginId) {
		List<Plugin> available = osgiService.availablePlugins();
		if (available == null) {
			return null;
		}
		for (Plugin plugin : available) {
			if (pluginId.equals(plugin.getPluginId())) {
				return plugin.version();
			}
		}
		return null;
	}
}
