package com.dsg.nexusmod.osgi;

import java.util.Optional;

/**
 * Persistência de chaves globais da base (valores de configuração do host que
 * não pertencem a um plugin específico).
 *
 * <p>Contrato puro, sem exposição de {@code java.sql}; a implementação concreta
 * vive na infraestrutura (por exemplo, sobre SQLite). É acessível aos plugins
 * via {@link PluginServices#appSettings()}.</p>
 *
 * <p>As operações envolvem persistência e podem lançar
 * {@link DataAccessException} em falhas de leitura/gravação. A implementação
 * deve ser segura para uso concorrente.</p>
 *
 * @see PluginSettingsRepository
 * @see DataAccessException
 * @see PluginServices#appSettings()
 */
public interface AppSettingsRepository {

	/**
	 * Lê o valor associado a uma chave global.
	 *
	 * @param key          chave da configuração
	 * @param defaultValue valor devolvido quando a chave não existe
	 * @return valor persistido ou {@code defaultValue}
	 */
	String get(String key, String defaultValue);

	/**
	 * Procura o valor associado a uma chave global.
	 *
	 * @param key chave da configuração
	 * @return {@link Optional} com o valor se a chave existir,
	 *         {@link Optional#empty()} caso contrário
	 */
	Optional<String> find(String key);

	/**
	 * Grava (inserindo ou atualizando) o valor de uma chave global.
	 *
	 * @param key   chave da configuração
	 * @param value valor a persistir
	 */
	void set(String key, String value);
}
