package com.dsg.nexusmod.osgi;

import java.util.Map;

/**
 * Persistência de configurações isoladas por plugin.
 *
 * <p>Mantém pares chave/valor por {@code pluginId}, evitando colisão entre
 * plugins. Semelhante a {@link AppSettingsRepository}, mas namespaced.
 * Acessível via {@link PluginServices#pluginSettings()}.</p>
 *
 * <p>Falhas de persistência podem ser relatadas como
 * {@link DataAccessException}. A implementação deve ser segura para uso
 * concorrente.</p>
 *
 * @see AppSettingsRepository
 * @see com.dsg.nexusmod.ui.SettingsService
 */
public interface PluginSettingsRepository {

	/**
	 * Lê um valor de configuração do plugin.
	 *
	 * @param pluginId     identificador do plugin
	 * @param key          chave da configuração
	 * @param defaultValue valor devolvido se a chave não existir
	 * @return valor persistido ou {@code defaultValue}
	 */
	String get(String pluginId, String key, String defaultValue);

	/**
	 * Grava (inserindo ou atualizando) um valor de configuração do plugin.
	 *
	 * @param pluginId identificador do plugin
	 * @param key      chave da configuração
	 * @param value    valor a persistir
	 */
	void set(String pluginId, String key, String value);

	/**
	 * Lista todas as configurações persistidas de um plugin.
	 *
	 * @param pluginId identificador do plugin
	 * @return mapa imutável ou cópia com chave/valor; vazio se não houver dados
	 */
	Map<String, String> getAll(String pluginId);
}
