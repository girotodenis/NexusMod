package com.dsg.nexusmod.security;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Implementação em memória para testes e contextos transitórios onde não há
 * diretório de aplicação disponível.
 */
public final class InMemorySecretStore implements SecretStore {

	private final Map<String, String> values = new LinkedHashMap<>();

	@Override
	public synchronized Optional<String> find(String key) {
		return Optional.ofNullable(values.get(requireKey(key)));
	}

	@Override
	public synchronized void put(String key, String value) {
		String safeKey = requireKey(key);
		Objects.requireNonNull(value, "value");
		values.put(safeKey, value);
	}

	@Override
	public synchronized boolean remove(String key) {
		if (key == null || key.isBlank()) {
			return false;
		}
		return values.remove(key) != null;
	}

	@Override
	public synchronized boolean isAvailable() {
		return true;
	}

	@Override
	public String toString() {
		return "InMemorySecretStore[keys=" + values.size() + "]";
	}

	static String requireKey(String key) {
		if (key == null || key.isBlank() || key.indexOf('\0') >= 0) {
			throw new IllegalArgumentException("Chave de segredo inválida");
		}
		return key;
	}
}
