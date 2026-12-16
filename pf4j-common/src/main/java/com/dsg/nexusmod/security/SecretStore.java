package com.dsg.nexusmod.security;

import java.util.Optional;

/**
 * Armazenamento de segredos (chaves de API, tokens). Implementações devem
 * preferir o credential store do sistema operacional e nunca incluir o valor
 * do segredo em logs, exceções ou {@code toString}.
 */
public interface SecretStore {

	/**
	 * Lê um segredo. Retorna vazio quando a chave não existe ou o segredo não
	 * pode ser lido com segurança.
	 */
	Optional<String> find(String key);

	default String get(String key, String defaultValue) {
		return find(key).orElse(defaultValue);
	}

	/**
	 * Grava (ou substitui) um segredo. Nunca deve lançar exceção contendo o
	 * valor gravado.
	 */
	void put(String key, String value);

	/**
	 * Remove um segredo. Retorna {@code true} quando havia um valor removido.
	 */
	boolean remove(String key);

	/**
	 * Indica se algum backend de armazenamento está disponível.
	 */
	default boolean isAvailable() {
		return true;
	}
}
