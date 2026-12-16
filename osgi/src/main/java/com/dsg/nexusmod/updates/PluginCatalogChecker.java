package com.dsg.nexusmod.updates;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.Plugin;

/**
 * Executa a verificação manual/automática do catálogo e publica os estados
 * resultantes.
 */
public class PluginCatalogChecker {

	private static final Logger log = LoggerFactory.getLogger(PluginCatalogChecker.class);

	private final OSGiFramework osgiService;
	private final PluginUpdateSettings settings;
	private final PluginCatalogClient catalogClient;
	private final PluginUpdateNotifier notifier;
	private final PluginUpdateStatusFactory statusFactory;

	public PluginCatalogChecker(OSGiFramework osgiService, PluginUpdateSettings settings,
			PluginCatalogClient catalogClient, PluginUpdateNotifier notifier,
			PluginUpdateStatusFactory statusFactory) {
		this.osgiService = osgiService;
		this.settings = settings;
		this.catalogClient = catalogClient;
		this.notifier = notifier;
		this.statusFactory = statusFactory;
	}

	public void performCheck(boolean manual) {
		PluginCatalog catalog;
		try {
			catalog = catalogClient.fetch();
		} catch (PluginUpdateException ex) {
			if (manual) {
				throw ex;
			}
			log.warn("Verificação automática do catálogo falhou: {}", ex.getMessage());
			return;
		} catch (RuntimeException ex) {
			PluginUpdateException wrapped = new PluginUpdateException(
					PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
					"Falha ao buscar o catálogo de plugins: " + describe(ex),
					ex);
			if (manual) {
				throw wrapped;
			}
			log.warn("Verificação automática do catálogo falhou: {}", wrapped.getMessage());
			return;
		}
		Instant checkedAt = Instant.now();
		try {
			settings.saveLastCheckedAt(checkedAt);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível persistir a última verificação do catálogo", ex);
		}
		publishCatalogStatuses(catalog, checkedAt);
	}

	private void publishCatalogStatuses(PluginCatalog catalog, Instant checkedAt) {
		Map<String, String> installedVersions = new LinkedHashMap<>();
		List<Plugin> available = osgiService.availablePlugins();
		if (available != null) {
			for (Plugin plugin : available) {
				String pluginId = plugin.getPluginId();
				if (pluginId != null) {
					installedVersions.put(pluginId, plugin.version());
				}
			}
		}
		Map<String, PluginUpdateStatus> computed = new LinkedHashMap<>();
		for (PluginRelease release : catalog.releases()) {
			String pluginId = release.pluginId();
			if (installedVersions.containsKey(pluginId)) {
				computed.put(pluginId,
						statusFactory.buildStatus(pluginId, installedVersions.get(pluginId), release, checkedAt));
			} else {
				computed.put(pluginId, PluginUpdateStatusFactory.buildCatalogOnlyStatus(release, checkedAt));
			}
		}
		notifier.publishCatalogStatuses(computed);
	}

	static String describe(Throwable throwable) {
		if (throwable == null) {
			return "erro desconhecido";
		}
		String message = throwable.getMessage();
		if (message == null || message.isBlank()) {
			message = throwable.getClass().getSimpleName();
		}
		return message;
	}
}
