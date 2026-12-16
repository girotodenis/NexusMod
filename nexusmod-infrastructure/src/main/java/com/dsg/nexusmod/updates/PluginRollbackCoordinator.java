package com.dsg.nexusmod.updates;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.PluginRuntime;

/**
 * Executa o rollback de plugins usando o {@link PluginInstaller} e atualiza o
 * estado publicado.
 *
 * <p>Após restaurar uma versão anterior pelo pipeline transacional do
 * {@link PluginInstaller}, o coordenador recalcula o
 * {@link PluginUpdateStatus} do plugin (versão instalada, release conhecido,
 * backups disponíveis e data da última verificação), publica o novo estado no
 * {@link PluginUpdateNotifier} para que a UI seja notificada e completa o
 * {@link CompletableFuture} entregue pelo chamador. Falhas são reportadas
 * completando o future excepcionalmente com {@link PluginUpdateException}
 * (código {@link PluginUpdateErrorCode#ROLLBACK_FAILED} quando não houver um
 * código mais específico).</p>
 *
 * @see PluginInstaller#rollback(String, String)
 * @see PluginUpdateNotifier
 */
public class PluginRollbackCoordinator {

	/** Logger para registrar falhas de rollback. */
	private static final Logger log = LoggerFactory.getLogger(PluginRollbackCoordinator.class);

	/** Runtime OSGi/PF4J consultado para descobrir a versão instalada. */
	private final PluginRuntime osgiService;
	/** Executor das operações transacionais de troca/rollback. */
	private final PluginInstaller installer;
	/** Configurações persistidas (usadas para recuperar a última verificação). */
	private final PluginUpdateSettings settings;
	/** Cliente de catálogo, usado para descobrir o release via cache. */
	private final PluginCatalogClient catalogClient;
	/** Publicador de estados observado pela UI. */
	private final PluginUpdateNotifier notifier;
	/** Fábrica que monta o {@link PluginUpdateStatus} atualizado. */
	private final PluginUpdateStatusFactory statusFactory;

	/**
	 * Cria o coordenador de rollback.
	 *
	 * @param osgiService   runtime de plugins para consultar a versão instalada
	 * @param installer     instalador responsável pela troca transacional
	 * @param settings      configurações de atualização persistidas
	 * @param catalogClient cliente de catálogo para resolver metadados do
	 *                      release a partir do cache
	 * @param notifier      notificador de estados para a UI
	 * @param statusFactory fábrica de {@link PluginUpdateStatus}
	 */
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

	/**
	 * Aplica o rollback para {@code targetVersion}, recalcula e publica o
	 * status do plugin e conclui o {@code future}.
	 *
	 * <p>Em caso de sucesso o future é completado com {@code null}. Em caso de
	 * exceção durante o rollback, o future é completado excepcionalmente com
	 * uma {@link PluginUpdateException} (preservando a exceção original quando
	 * já for desse tipo; caso contrário usando
	 * {@link PluginUpdateErrorCode#ROLLBACK_FAILED}).</p>
	 *
	 * @param pluginId      id do plugin a restaurar
	 * @param targetVersion versão de backup a ser restaurada
	 * @param future        future do chamador que será concluído ao final
	 */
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

	/**
	 * Resolve o {@link PluginRelease} do plugin: reutiliza o release já
	 * conhecido no status anterior ou procura no catálogo em cache. Falhas ao
	 * consultar o cache são silenciadas e resultam em {@code null}.
	 *
	 * @param pluginId id do plugin
	 * @param current  release atual já conhecido, se houver
	 * @return o release encontrado ou {@code null}
	 */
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

	/**
	 * Converte uma exceção genérica em {@link PluginUpdateException} tipada.
	 *
	 * @param ex           exceção capturada
	 * @param fallbackCode código usado quando {@code ex} não é uma
	 *                     {@link PluginUpdateException}
	 * @param context      prefixo textual para a mensagem da nova exceção
	 * @return {@code ex} se já for {@link PluginUpdateException}; caso
	 *         contrário, uma nova exceção com o código de fallback
	 */
	private static PluginUpdateException asUpdateException(RuntimeException ex, PluginUpdateErrorCode fallbackCode,
			String context) {
		if (ex instanceof PluginUpdateException updateException) {
			return updateException;
		}
		return new PluginUpdateException(fallbackCode, context + ": " + PluginCatalogChecker.describe(ex), ex);
	}
}
