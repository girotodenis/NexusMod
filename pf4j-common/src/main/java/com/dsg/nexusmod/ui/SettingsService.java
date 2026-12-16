package com.dsg.nexusmod.ui;

import java.util.List;
import java.util.Map;

/**
 * Serviço central de configurações globais. Permite que plugins persistam
 * valores simples (chave/valor) de forma isolada por plugin e registrem
 * seções de configuração na tela de configurações globais.
 */
public interface SettingsService {

	/**
	 * Lê uma configuração do plugin. Retorna {@code defaultValue} quando a chave
	 * não existe.
	 */
	String get(String pluginId, String key, String defaultValue);

	/**
	 * Grava (ou atualiza) uma configuração do plugin.
	 */
	void set(String pluginId, String key, String value);

	/**
	 * Retorna todas as configurações do plugin como um mapa chave/valor.
	 */
	Map<String, String> getAll(String pluginId);

	/**
	 * Registra uma seção de configurações contribuída por um plugin.
	 */
	void register(SettingsContributor contributor);

	/**
	 * Remove uma seção de configurações previamente registrada (usado ao
	 * remover/restaurar plugins).
	 */
	default boolean unregister(SettingsContributor contributor) {
		return false;
	}

	/**
	 * Retorna todas as seções de configurações registradas.
	 */
	List<SettingsContributor> getContributors();
}
