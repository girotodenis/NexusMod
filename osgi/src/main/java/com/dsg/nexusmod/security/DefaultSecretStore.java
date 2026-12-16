package com.dsg.nexusmod.security;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@link SecretStore} que prefere o credential store do SO e cai para o
 * armazenamento local protegido quando ele não está disponível. Nenhum valor
 * de segredo é incluído em logs, exceções ou {@code toString}.
 */
public final class DefaultSecretStore implements SecretStore {

	private static final Logger log = LoggerFactory.getLogger(DefaultSecretStore.class);

	private final List<SecretBackend> backends;

	public DefaultSecretStore(SecretBackend... backends) {
		this(backends == null ? List.of() : Arrays.asList(backends));
	}

	public DefaultSecretStore(List<SecretBackend> backends) {
		this.backends = backends == null ? List.of() : List.copyOf(backends);
	}

	/**
	 * Cria o store padrão da aplicação: credential store do SO primeiro,
	 * fallback em {@code appHome/secrets}.
	 */
	public static DefaultSecretStore forAppHome(Path appHome) {
		Path safeHome = appHome.toAbsolutePath().normalize();
		return new DefaultSecretStore(List.of(
				OsCredentialSecretBackend.detect(),
				new LocalProtectedSecretBackend(safeHome.resolve("secrets"))));
	}

	/**
	 * Cria um store com apenas o fallback local protegido.
	 */
	public static DefaultSecretStore localOnly(Path appHome) {
		Path safeHome = appHome.toAbsolutePath().normalize();
		return new DefaultSecretStore(List.of(new LocalProtectedSecretBackend(safeHome.resolve("secrets"))));
	}

	@Override
	public Optional<String> find(String key) {
		String safeKey = requireKey(key);
		for (SecretBackend backend : backends) {
			try {
				if (!backend.isAvailable()) {
					continue;
				}
				Optional<String> value = backend.read(safeKey);
				if (value != null && value.isPresent() && !value.get().isBlank()) {
					return value;
				}
			} catch (RuntimeException ex) {
				log.warn("Falha ao ler segredo do backend {}: {}", backend.name(), ex.getClass().getSimpleName());
			}
		}
		return Optional.empty();
	}

	@Override
	public void put(String key, String value) {
		String safeKey = requireKey(key);
		if (value == null) {
			throw new IllegalArgumentException("Segredo não informado");
		}
		for (SecretBackend backend : backends) {
			try {
				if (!backend.isAvailable()) {
					continue;
				}
				backend.write(safeKey, value);
				return;
			} catch (RuntimeException ex) {
				log.warn("Falha ao gravar segredo no backend {}: {}", backend.name(),
						ex.getClass().getSimpleName());
			}
		}
		throw new IllegalStateException("Não foi possível armazenar o segredo com segurança");
	}

	@Override
	public boolean remove(String key) {
		String safeKey = requireKey(key);
		boolean removed = false;
		for (SecretBackend backend : backends) {
			try {
				if (!backend.isAvailable()) {
					continue;
				}
				removed |= backend.delete(safeKey);
			} catch (RuntimeException ex) {
				log.warn("Falha ao remover segredo do backend {}: {}", backend.name(),
						ex.getClass().getSimpleName());
			}
		}
		return removed;
	}

	@Override
	public boolean isAvailable() {
		for (SecretBackend backend : backends) {
			try {
				if (backend.isAvailable()) {
					return true;
				}
			} catch (RuntimeException ignored) {
				// backend indisponível
			}
		}
		return false;
	}

	/**
	 * Migra uma chave legada do {@code SettingsService} para este store.
	 */
	public boolean migrateFromSettings(com.dsg.nexusmod.ui.SettingsService settingsService,
			String namespace, String legacyKey, String secretKey) {
		return SecretMigration.migrate(settingsService, namespace, legacyKey, this, secretKey);
	}

	private static String requireKey(String key) {
		if (key == null || key.isBlank() || key.indexOf('\0') >= 0) {
			throw new IllegalArgumentException("Chave de segredo inválida");
		}
		return key;
	}

	@Override
	public String toString() {
		List<String> names = new ArrayList<>();
		for (SecretBackend backend : backends) {
			names.add(backend.name());
		}
		return "DefaultSecretStore[backends=" + names + "]";
	}
}
