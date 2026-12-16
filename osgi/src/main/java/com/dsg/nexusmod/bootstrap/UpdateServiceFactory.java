package com.dsg.nexusmod.bootstrap;

import java.net.http.HttpClient;
import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.PluginLoader;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.DefaultPluginUpdateService;
import com.dsg.nexusmod.updates.LoggingPluginUpdateService;
import com.dsg.nexusmod.updates.PluginArtifactValidator;
import com.dsg.nexusmod.updates.PluginBackupStore;
import com.dsg.nexusmod.updates.PluginCatalogClient;
import com.dsg.nexusmod.updates.PluginDownloader;
import com.dsg.nexusmod.updates.PluginInstaller;
import com.dsg.nexusmod.updates.PluginOperationLock;
import com.dsg.nexusmod.updates.PluginUiHooks;
import com.dsg.nexusmod.updates.PluginUpdatePaths;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateSettings;
import com.dsg.nexusmod.updates.RetryingPluginCatalogClient;
import com.dsg.ui.AppController;

/**
 * Use-case de montagem do serviço de atualização de plugins.
 */
public final class UpdateServiceFactory {

	private static final Logger log = LoggerFactory.getLogger(UpdateServiceFactory.class);

	private UpdateServiceFactory() {
	}

	public static PluginUpdateService create(Path appHome, OSGiFramework osgiCore, SettingsService settingsService,
			PluginLoader loader, PluginOperationLock operationLock, AppController app, EventBus eventBus) {
		if (settingsService == null) {
			log.warn("Serviço de atualização de plugins não iniciado: configurações indisponíveis");
			return null;
		}
		try {
			PluginUpdatePaths paths = new PluginUpdatePaths(appHome);
			PluginUpdateSettings updateSettings = new PluginUpdateSettings(settingsService);
			PluginBackupStore backupStore = new PluginBackupStore(paths);
			PluginArtifactValidator validator = new PluginArtifactValidator();
			PluginCatalogClient catalogClient = new RetryingPluginCatalogClient(updateSettings, 3, 250L);
			HttpClient httpClient = HttpClient.newBuilder()
					.connectTimeout(PluginCatalogClient.DEFAULT_CONNECT_TIMEOUT)
					.followRedirects(HttpClient.Redirect.NEVER)
					.build();
			PluginDownloader downloader = new PluginDownloader(paths, httpClient,
					Math.toIntExact(PluginUpdateSettings.MAX_JAR_BYTES));
			PluginUiHooks uiHooks = UiHooksFactory.create(app, eventBus);
			PluginInstaller installer = new PluginInstaller(osgiCore, backupStore, operationLock,
					paths, validator, uiHooks, loader, updateSettings.backupKeep());
			PluginUpdateService service = new DefaultPluginUpdateService(osgiCore, settingsService, paths,
					updateSettings, catalogClient, downloader, validator, installer, backupStore);
			return new LoggingPluginUpdateService(service);
		} catch (RuntimeException e) {
			log.error("Erro ao inicializar o serviço de atualização de plugins", e);
			return null;
		}
	}
}
