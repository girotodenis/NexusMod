package com.dsg.nexusmod.updates;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.PluginRuntime;
import com.dsg.nexusmod.osgi.Plugin;

/**
 * Executa a verificação do catálogo de plugins (manual ou automática) e
 * publica os estados de atualização resultantes.
 *
 * <p>Colabora com {@link PluginCatalogClient} para obter o catálogo resolvido,
 * com {@link PluginRuntime} para descobrir as versões instaladas, com
 * {@link PluginUpdateStatusFactory} para comparar versões e montar cada
 * {@link PluginUpdateStatus}, e com {@link PluginUpdateNotifier} para
 * distribuir os status aos ouvintes da UI. Ao final, persiste o instante da
 * verificação em {@link PluginUpdateSettings}.</p>
 *
 * <p>Em verificações automáticas ({@code manual == false}), falhas de rede ou
 * de validação são registradas em log e engolidas para não interromper o boot
 * nem o agendamento periódico; em verificações manuais, a exceção tipada é
 * propagada ao chamador (normalmente o future devolvido pelo
 * {@link DefaultPluginUpdateService}).</p>
 */
public class PluginCatalogChecker {

	private static final Logger log = LoggerFactory.getLogger(PluginCatalogChecker.class);

	/** Runtime de plugins usado para consultar versões instaladas. */
	private final PluginRuntime osgiService;
	/** Configurações persistidas do serviço de atualização. */
	private final PluginUpdateSettings settings;
	/** Cliente HTTP que fornece o catálogo e os metadados dos plugins. */
	private final PluginCatalogClient catalogClient;
	/** Publicador de status para os ouvintes registrados. */
	private final PluginUpdateNotifier notifier;
	/** Fábrica responsável por calcular o status de cada plugin. */
	private final PluginUpdateStatusFactory statusFactory;

	/**
	 * Cria o verificador com suas dependências.
	 *
	 * @param osgiService runtime de plugins para listar os plugins instalados
	 * @param settings configurações do serviço de atualização
	 * @param catalogClient cliente do catálogo central e de {@code plugin.xml}
	 * @param notifier publicador de status para a interface
	 * @param statusFactory fábrica de status de atualização
	 */
	public PluginCatalogChecker(PluginRuntime osgiService, PluginUpdateSettings settings,
			PluginCatalogClient catalogClient, PluginUpdateNotifier notifier,
			PluginUpdateStatusFactory statusFactory) {
		this.osgiService = osgiService;
		this.settings = settings;
		this.catalogClient = catalogClient;
		this.notifier = notifier;
		this.statusFactory = statusFactory;
	}

	/**
	 * Busca o catálogo, persiste o horário da verificação e publica os status
	 * de todos os plugins catalogados.
	 *
	 * <p>Em caso de {@link PluginUpdateException} ou de outra
	 * {@link RuntimeException} na busca do catálogo: quando {@code manual} é
	 * {@code true}, a falha é propagada (envolvida em
	 * {@link PluginUpdateErrorCode#CATALOG_UNAVAILABLE} se necessário); quando
	 * {@code false}, apenas um aviso é registrado e o método retorna sem
	 * publicar nada. Falhas ao gravar {@code lastCheckedAt} não abortam a
	 * verificação.</p>
	 *
	 * @param manual {@code true} para verificação disparada pelo usuário,
	 *        {@code false} para verificação automática/agendada
	 * @throws PluginUpdateException quando a busca falha em modo manual
	 */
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

	/**
	 * Monta e publica um {@link PluginUpdateStatus} para cada release do
	 * catálogo.
	 *
	 * <p>Plugins instalados têm o status calculado por
	 * {@link PluginUpdateStatusFactory#buildStatus(String, String, PluginRelease, Instant)};
	 * plugins presentes apenas no catálogo recebem o status de catálogo
	 * somente, permitindo a instalação pela UI. O mapa preserva a ordem do
	 * catálogo e é entregue ao {@link PluginUpdateNotifier}.</p>
	 *
	 * @param catalog catálogo resolvido obtido do cliente
	 * @param checkedAt instante em que a verificação foi concluída
	 */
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

	/**
	 * Extrai uma mensagem legível de uma exceção, usando o nome da classe
	 * quando não há mensagem.
	 *
	 * @param throwable exceção a descrever, possivelmente {@code null}
	 * @return mensagem ou {@code "erro desconhecido"}
	 */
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
