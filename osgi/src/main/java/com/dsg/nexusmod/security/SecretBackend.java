package com.dsg.nexusmod.security;

import java.util.Optional;

/**
 * Backend de armazenamento seguro de segredos (credential store do SO ou
 * arquivo local protegido).
 */
public interface SecretBackend {

	String name();

	boolean isAvailable();

	Optional<String> read(String key);

	void write(String key, String value);

	boolean delete(String key);
}
