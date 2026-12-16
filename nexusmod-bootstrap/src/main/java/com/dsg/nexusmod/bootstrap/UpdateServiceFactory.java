package com.dsg.nexusmod.bootstrap;

import java.net.http.HttpClient;
import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.osgi.PluginRuntime;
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
 * Fábrica responsável por montar o grafo de dependências do serviço de
 * atualização online de plugins.
 *
 * <p>Cria os componentes do subsistema de atualização — caminhos, configurações
 * ({@link PluginUpdateSettings}), armazenamento de backups
 * ({@link PluginBackupStore}), validador de artefatos
 * ({@link PluginArtifactValidator}), cliente de catálogo com retentativa
 * ({@link RetryingPluginCatalogClient}), downloader HTTP
 * ({@link PluginDownloader}), hooks de UI ({@link UiHooksFactory}) e instalador
 * transacional ({@link PluginInstaller}) — e os conecta em um
 * {@link DefaultPluginUpdateService}.</p>
 *
 * <p>O cliente HTTP é configurado sem seguir redirecionamentos automaticamente
 * (o downloader revalida cada salto) e com timeout de conexão padrão. O
 * serviço retornado é um {@link PluginUpdateService} não decorado; cabe ao
 * bootstrap (via {@code DecoratorChain}) envolvê-lo com retentativa e logging,
 * além de chamar {@code start()}.</p>
 *
 * <p>A classe é utilitária e sem estado. {@link #create} nunca lança exceções
 * de inicialização: em caso de configuração ausente ou erro de montagem,
 * registra o problema no log e retorna {@code null}, permitindo que a
 * aplicação continue sem o recurso de atualização.</p>
 */
public final class UpdateServiceFactory {

	private static final Logger log = LoggerFactory.getLogger(UpdateServiceFactory.class);

	/**
	 * Construtor privado para impedir instanciação da classe utilitária.
	 */
	private UpdateServiceFactory() {
	}

	/**
	 * Monta e configura o serviço de atualização de plugins.
	 *
	 * <p>Se {@code settingsService} for {@code null}, não há como persistir
	 * configurações e o serviço não é criado. Falhas de montagem
	 * ({@link RuntimeException}, por exemplo tamanho máximo de JAR fora do
	 * intervalo de {@code int}) também resultam em {@code null} após log de
	 * erro.</p>
	 *
	 * @param appHome         diretório base da aplicação, usado para derivar
	 *                        cache, backups e staging.
	 * @param osgiCore        runtime de plugins consultado e manipulado durante
	 *                        instalações e rollbacks.
	 * @param settingsService serviço de configurações persistidas; se
	 *                        {@code null}, o serviço não é criado.
	 * @param loader          monitor da pasta de plugins notificado sobre
	 *                        instalações externas para sincronizar seu estado.
	 * @param operationLock   lock compartilhado que serializa trocas de JAR
	 *                        (escrita) com varreduras do watcher (leitura).
	 * @param app             controlador da UI usado pelos hooks de troca de
	 *                        versão; pode ser {@code null}.
	 * @param eventBus        barramento de eventos usado para solicitar
	 *                        recarga do menu; pode ser {@code null}.
	 * @return serviço de atualização configurado, ou {@code null} quando não
	 *         for possível inicializá-lo.
	 */
	public static PluginUpdateService create(Path appHome, PluginRuntime osgiCore, SettingsService settingsService,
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
			return service;
		} catch (RuntimeException e) {
			log.error("Erro ao inicializar o serviço de atualização de plugins", e);
			return null;
		}
	}
}
