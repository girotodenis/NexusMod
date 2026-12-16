package com.dsg.ui.settings;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.PluginVersion;

/**
 * Controla o aviso global único de novas versões por plugin/versão.
 *
 * <p>Antes de emitir a notificação "Nova versão X disponível", o
 * {@link PluginUpdateSection} consulta {@link #shouldNotify(String, String)}.
 * A última versão notificada é mantida em um cache concorrente em memória e
 * persistida no {@link SettingsService}, no namespace
 * {@value #NAMESPACE}, sob a chave
 * {@code plugins.update.lastNotified.<pluginId>}. Assim, o mesmo aviso não
 * reaparece a cada verificação periódica nem entre execuções do aplicativo,
 * mas uma versão mais nova volta a ser anunciada.</p>
 *
 * <p>A comparação de versões utiliza {@link PluginVersion}; se alguma das
 * versões não for SemVer válido, cai para comparação textual de diferença. As
 * operações são seguras para uso de múltiplas threads, toleram
 * {@code settingsService} nulo e não propagam falhas de persistência (apenas
 * registram aviso no log).</p>
 */
public class PluginUpdateNotificationTracker {

	/** Namespace das configurações globais onde a última versão notificada é salva. */
	public static final String NAMESPACE = "system";
	/** Prefixo da chave que guarda a última versão notificada de um plugin. */
	public static final String KEY_PREFIX = "plugins.update.lastNotified.";

	/** Logger para falhas não fatais de leitura/gravação da chave persistida. */
	private static final Logger log = LoggerFactory.getLogger(PluginUpdateNotificationTracker.class);

	/** Serviço de persistência chave/valor; pode ser {@code null}. */
	private final SettingsService settingsService;
	/** Cache em memória da última versão notificada por identificador de plugin. */
	private final ConcurrentMap<String, String> memory = new ConcurrentHashMap<>();

	/**
	 * Cria o rastreador de notificações.
	 *
	 * @param settingsService serviço de configurações para persistir a última
	 *        versão; quando {@code null}, o controle fica apenas em memória
	 */
	public PluginUpdateNotificationTracker(SettingsService settingsService) {
		this.settingsService = settingsService;
	}

	/**
	 * Monta a chave persistida da última versão notificada de um plugin.
	 *
	 * @param pluginId identificador do plugin
	 * @return chave no formato {@code plugins.update.lastNotified.<pluginId>}
	 */
	public static String keyFor(String pluginId) {
		return KEY_PREFIX + pluginId;
	}

	/**
	 * Decide se uma notificação de nova versão deve ser emitida.
	 *
	 * <p>Retorna {@code true} quando ainda não há versão registrada ou quando a
	 * candidata é considerada mais nova que a última notificada. Com versões
	 * SemVer válidas, compara com {@link PluginVersion#compareTo}; caso contrário,
	 * apenas verifica se o texto é diferente.</p>
	 *
	 * @param pluginId identificador do plugin; nulo/em branco suprime a notificação
	 * @param version versão candidata; nula/em branco suprime a notificação
	 * @return {@code true} se a notificação deve ser exibida
	 */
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

	/**
	 * Registra que uma versão foi notificada ao usuário.
	 *
	 * <p>Atualiza primeiro o cache em memória e depois persiste no
	 * {@link SettingsService}; falhas de escrita geram aviso no log sem
	 * interromper o fluxo. Valores nulos ou em branco são ignorados.</p>
	 *
	 * @param pluginId identificador do plugin
	 * @param version versão notificada
	 */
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

	/**
	 * Lê a última versão notificada, priorizando o cache em memória.
	 *
	 * @param pluginId identificador já normalizado do plugin
	 * @return última versão notificada, ou {@code null} se inexistente ou ilegível
	 */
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

	/**
	 * Apara espaços e converte texto vazio em {@code null}.
	 *
	 * @param value texto de entrada, possivelmente nulo
	 * @return texto sem espaços nas extremidades ou {@code null} se nulo/em branco
	 */
	private static String normalize(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}
}
