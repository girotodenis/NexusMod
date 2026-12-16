package com.dsg.nexusmod.osgi;

import java.util.Map;
import java.util.Optional;

/**
 * Estado compartilhado entre as telas de um plugin. Criado no carregamento do
 * plugin e descartado no dispose; substitui o uso de campos {@code static}
 * pelos plugins.
 *
 * <p>Funciona como um mapa chave/valor isolado por plugin, seguro para uso
 * concorrente na implementação padrão ({@link SimplePluginScope}). Ao fechar a
 * sessão, os atributos são limpados e novas inserções lançam
 * {@link IllegalStateException}.</p>
 *
 * @see PluginScope
 * @see SimplePluginScope
 */
public interface PluginSession extends AutoCloseable {

	/**
	 * Retorna o identificador do plugin dono da sessão.
	 *
	 * @return identificador do plugin
	 */
	String pluginId();

	/**
	 * Lê um atributo tipado da sessão.
	 *
	 * @param <T>  tipo esperado do valor
	 * @param key  chave do atributo
	 * @param type classe do tipo esperado
	 * @return {@link Optional} com o valor se presente e compatível com
	 *         {@code type}; {@link Optional#empty()} caso contrário (inclusive
	 *         se {@code key} ou {@code type} forem {@code null})
	 */
	<T> Optional<T> get(String key, Class<T> type);

	/**
	 * Lê um atributo da sessão sem verificação de tipo.
	 *
	 * @param key chave do atributo
	 * @return valor armazenado ou {@code null} se ausente/chave nula
	 */
	Object get(String key);

	/**
	 * Armazena ou remove um atributo na sessão.
	 *
	 * <p>Valores {@code null} removem a chave; chaves {@code null} são
	 * ignoradas.</p>
	 *
	 * @param key   chave do atributo
	 * @param value valor a armazenar; {@code null} remove a chave
	 * @throws IllegalStateException se a sessão já tiver sido fechada
	 */
	void put(String key, Object value);

	/**
	 * Retorna uma visão imutável (cópia) de todos os atributos da sessão.
	 *
	 * @return mapa imutável com os atributos atuais
	 */
	Map<String, Object> attributes();

	/**
	 * Indica se a sessão foi encerrada.
	 *
	 * @return {@code true} após {@link #close()}
	 */
	boolean isClosed();

	/**
	 * Encerra a sessão e limpa os atributos armazenados.
	 *
	 * <p>Implementações devem ser idempotentes; após o fechamento,
	 * {@link #isClosed()} retorna {@code true}.</p>
	 */
	@Override
	void close();
}
