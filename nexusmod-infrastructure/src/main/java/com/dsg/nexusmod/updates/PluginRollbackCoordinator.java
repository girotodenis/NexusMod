package com.dsg.nexusmod.updates;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.PluginRuntime;

/**
 * Executa o rollback de plugins usando o {@link PluginInstaller} e atualiza o
 * estado publicado.
 */
public class PluginRollbackCoordinator {

	private static final Logger log = LoggerFactory.getLogger(PluginRollbackCoordinator.class);

	private final PluginRuntime osgiService;
	private final PluginInstaller installer;
	private final PluginUpdateSettings settings;
	private final PluginCatalogClient catalogClient;
	private final PluginUpdateNotifier notifier;
	private final PluginUpdateStatusFactory statusFactory;

	public PluginRollbackCoordinator(PluginRuntime osgiService, PluginInstaller installer,
			PluginUpdateSettings settings, PluginCatalogClient catalogClient, PluginUpdateNotifier notifier,
			PluginUpdateStatusFactory statusFactory) {
		this.osgiService = osgiService;
		this.installer = installer;
		this.settings = settings;
		this.catalogClient = catalogClient;
		this.notifier = notifier;
		this.statusFactory = statusFactory;
	}

	public void runRollback(String pluginId, String targetVersion, CompletableFuture<Void> future) {
		try {
			installer.rollback(pluginId, targetVersion);
			PluginUpdateStatus previous = notifier.statusOf(pluginId);
			PluginRelease release = resolveRelease(pluginId, previous == null ? null : previous.release());
			Instant lastCheckedAt = previous == null
					? settings.lastCheckedAt().orElse(null)
					: previous.lastCheckedAt();
			String installedVersion = PluginUpdateStatusFactory.currentInstalledVersion(osgiService, pluginId);
			if (installedVersion == null) {
				installedVersion = targetVersion;
			}
			PluginUpdateStatus updated = statusFactory.buildStatus(
					pluginId, installedVersion, release, statusFactory.effectiveCheckedAt(lastCheckedAt));
			notifier.publishStatus(updated);
			future.complete(null);
		} catch (RuntimeException ex) {
			log.warn("Falha ao aplicar rollback do plugin {} para {}: {}",
					pluginId, targetVersion, ex.getMessage());
			future.completeExceptionally(asUpdateException(
					ex,
					PluginUpdateErrorCode.ROLLBACK_FAILED,
					"Falha ao aplicar rollback do plugin '" + pluginId + "'"));
		}
	}

	private PluginRelease resolveRelease(String pluginId, PluginRelease current) {
		if (current != null) {
			return current;
		}
		try {
			return catalogClient.cachedCatalog()
					.flatMap(catalog -> catalog.releases().stream()
							.filter(release -> pluginId.equals(release.pluginId()))
							.findFirst())
					.orElse(null);
		} catch (RuntimeException ex) {
			return null;
		}
	}

	private static PluginUpdateException asUpdateException(RuntimeException ex, PluginUpdateErrorCode fallbackCode,
			String context) {
		if (ex instanceof PluginUpdateException updateException) {
			return updateException;
		}
		return new PluginUpdateException(fallbackCode, context + ": " + PluginCatalogChecker.describe(ex), ex);
	}
}
