package com.dsg.nexusmod.updates;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.AppInfo;
import com.dsg.nexusmod.osgi.PluginRuntime;
import com.dsg.nexusmod.osgi.Plugin;

/**
 * Monta {@link PluginUpdateStatus} a partir do catálogo, da versão instalada e
 * dos backups disponíveis.
 *
 * <p>Concentra as regras de negócio da atualização: {@link #isUpdateAvailable}
 * considera atualização disponível somente quando a versão do catálogo é
 * estritamente maior que a instalada (comparação SemVer via
 * {@link PluginVersion}) e quando o {@code minAppVersion} do release é
 * compatível com {@link AppInfo#VERSION}; {@link #safeRollbackVersions}
 * consulta os backups locais sem propagar falhas; e
 * {@link #currentInstalledVersion} consulta o {@link PluginRuntime} para
 * descobrir a versão efetivamente carregada.</p>
 */
public class PluginUpdateStatusFactory {

	/** Logger para falhas ao consultar backups. */
	private static final Logger log = LoggerFactory.getLogger(PluginUpdateStatusFactory.class);

	/** Origem das versões disponíveis para rollback. */
	private final PluginBackupStore backupStore;
	/** Configurações usadas para recuperar a última verificação persistida. */
	private final PluginUpdateSettings settings;

	/**
	 * Cria a fábrica de status.
	 *
	 * @param backupStore armazenamento de backups para listar versões
	 *                    restauráveis
	 * @param settings    configurações de atualização
	 */
	public PluginUpdateStatusFactory(PluginBackupStore backupStore, PluginUpdateSettings settings) {
		this.backupStore = backupStore;
		this.settings = settings;
	}

	/**
	 * Monta o status completo de um plugin instalado.
	 *
	 * <p>As versões de rollback listadas nos backups são filtradas para excluir
	 * a versão atualmente instalada; {@code canRollback} indica se restou ao
	 * menos uma versão anterior. A disponibilidade de atualização é calculada
	 * por {@link #isUpdateAvailable(PluginRelease, String)}.</p>
	 *
	 * @param pluginId         id do plugin
	 * @param installedVersion versão instalada atualmente
	 * @param release          release do catálogo, se conhecido (pode ser
	 *                         {@code null})
	 * @param lastCheckedAt    instante da última verificação (pode ser
	 *                         {@code null})
	 * @return o status consolidado do plugin
	 */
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

	/**
	 * Monta um status para um plugin presente apenas no catálogo (não
	 * instalado), sem versão instalada nem possibilidade de rollback.
	 *
	 * @param release       release do catálogo
	 * @param lastCheckedAt instante da última verificação (pode ser
	 *                      {@code null})
	 * @return status com {@code installedVersion} nulo e
	 *         {@code updateAvailable}/{@code canRollback} falsos
	 */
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

	/**
	 * Determina se existe atualização disponível: o release precisa existir,
	 * tanto a versão instalada quanto a do release precisam ser SemVer válidas,
	 * a versão do release deve ser estritamente maior que a instalada e o app
	 * deve satisfazer {@code minAppVersion} (ver
	 * {@link #isAppCompatible(PluginRelease)}).
	 *
	 * @param release          release mais recente do catálogo
	 * @param installedVersion versão instalada
	 * @return {@code true} se uma atualização deve ser oferecida
	 */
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

	/**
	 * Verifica se o release é compatível com a versão atual do aplicativo:
	 * compara {@code minAppVersion} (padrão {@code 0.0.0} quando ausente) com
	 * {@link AppInfo#VERSION} via SemVer.
	 *
	 * @param release release a verificar (pode ser {@code null})
	 * @return {@code true} se {@code minAppVersion <= AppInfo.VERSION}; falso
	 *         se o release for nulo ou as versões forem inválidas
	 */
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

	/**
	 * Resolve o instante de verificação efetivo: usa {@code lastCheckedAt} se
	 * fornecido ou, caso contrário, lê o valor persistido nas configurações;
	 * falhas de leitura resultam em {@code null}.
	 *
	 * @param lastCheckedAt valor preferencial (pode ser {@code null})
	 * @return instante efetivo ou {@code null}
	 */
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

	/**
	 * Lista as versões de backup disponíveis para rollback, capturando
	 * exceções do armazenamento e retornando lista vazia em caso de erro.
	 *
	 * @param pluginId id do plugin
	 * @return versões de backup (lista vazia se indisponível)
	 */
	public List<String> safeRollbackVersions(String pluginId) {
		try {
			return backupStore.versions(pluginId);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível listar backups do plugin {}: {}", pluginId, ex.getMessage());
			return List.of();
		}
	}

	/**
	 * Descobre a versão instalada de um plugin consultando os plugins
	 * disponíveis no {@link PluginRuntime}.
	 *
	 * @param osgiService runtime de plugins
	 * @param pluginId    id do plugin
	 * @return versão do plugin ou {@code null} se não estiver instalado
	 */
	public static String currentInstalledVersion(PluginRuntime osgiService, String pluginId) {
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
