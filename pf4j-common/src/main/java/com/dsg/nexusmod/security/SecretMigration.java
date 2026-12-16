package com.dsg.nexusmod.security;

import com.dsg.nexusmod.ui.SettingsService;

/**
 * Migra segredos persistidos legadamente no {@link SettingsService} para o
 * {@link SecretStore}, sem registrar o valor em logs e sem tocar nas demais
 * chaves de configuração.
 */
public final class SecretMigration {

	private SecretMigration() {
	}

	/**
	 * Migra o valor legado quando o segredo ainda não existe no store. Em
	 * seguida limpa a chave legada para evitar duplicidade.
	 *
	 * @return {@code true} quando o valor legado foi migrado para o store
	 */
	public static boolean migrate(SettingsService settingsService, String namespace, String legacyKey,
			SecretStore secretStore, String secretKey) {
		if (settingsService == null || namespace == null || legacyKey == null || secretStore == null
				|| secretKey == null) {
			return false;
		}
		String legacy = settingsService.get(namespace, legacyKey, "");
		boolean migrated = false;
		if (legacy == null || legacy.isBlank()) {
			return false;
		}
		try {
			if (secretStore.find(secretKey).isEmpty()) {
				secretStore.put(secretKey, legacy);
				migrated = true;
			}
		} catch (RuntimeException ex) {
			// Mantém a chave legada intacta quando o store não está disponível.
			return false;
		}
		settingsService.set(namespace, legacyKey, "");
		return migrated;
	}
}
