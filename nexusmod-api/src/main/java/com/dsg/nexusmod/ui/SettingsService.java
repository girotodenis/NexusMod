package com.dsg.nexusmod.ui;

import java.util.List;
import java.util.Map;

/**
 * Serviço central de configurações globais. Permite que plugins persistam
 * valores simples (chave/valor) de forma isolada por plugin e registrem
 * seções de configuração na tela de configurações globais.
 */
public interface SettingsService {

	String get(String pluginId, String key, String defaultValue);

	void set(String pluginId, String key, String value);

	Map<String, String> getAll(String pluginId);

	void register(SettingsContributor contributor);

	/**
	 * Remove uma seção de configurações contribuída por um plugin.
	 */
	default void unregister(SettingsContributor contributor) {
	}

	List<SettingsContributor> getContributors();
}
