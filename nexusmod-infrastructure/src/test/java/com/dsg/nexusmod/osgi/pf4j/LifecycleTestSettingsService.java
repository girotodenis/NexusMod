package com.dsg.nexusmod.osgi.pf4j;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * Implementação em memória de {@link SettingsService} usada pelos testes de ciclo de vida para
 * armazenar valores por plugin e manter os contribuidores registrados.
 */
final class LifecycleTestSettingsService implements SettingsService {

	private final Map<String, Map<String, String>> values = new LinkedHashMap<>();
	private final List<SettingsContributor> contributors = new CopyOnWriteArrayList<>();

	/**
	 * Lê um valor de configuração do plugin, retornando o padrão quando ausente.
	 *
	 * @param pluginId identificador do plugin
	 * @param key chave de configuração
	 * @param defaultValue valor padrão
	 * @return valor armazenado ou {@code defaultValue}
	 */
	@Override
	public String get(String pluginId, String key, String defaultValue) {
		Map<String, String> map = values.get(pluginId);
		return map == null ? defaultValue : map.getOrDefault(key, defaultValue);
	}

	/**
	 * Armazena um valor de configuração para o plugin.
	 *
	 * @param pluginId identificador do plugin
	 * @param key chave de configuração
	 * @param value valor a armazenar
	 */
	@Override
	public void set(String pluginId, String key, String value) {
		values.computeIfAbsent(pluginId, id -> new LinkedHashMap<>()).put(key, value);
	}

	/**
	 * Retorna uma cópia de todas as configurações armazenadas para o plugin.
	 *
	 * @param pluginId identificador do plugin
	 * @return mapa de chaves e valores, nunca nulo
	 */
	@Override
	public Map<String, String> getAll(String pluginId) {
		Map<String, String> map = values.get(pluginId);
		return map == null ? new LinkedHashMap<>() : new LinkedHashMap<>(map);
	}

	/**
	 * Registra um contribuidor de configurações, ignorando valores nulos.
	 *
	 * @param contributor contribuidor a registrar
	 */
	@Override
	public void register(SettingsContributor contributor) {
		if (contributor != null) {
			contributors.add(contributor);
		}
	}

	/**
	 * Remove um contribuidor de configurações por identidade ou por igualdade de
	 * {@link SettingsContributor#id()}.
	 *
	 * @param contributor contribuidor a remover
	 */
	@Override
	public void unregister(SettingsContributor contributor) {
		if (contributor != null) {
			contributors.removeIf(current -> current == contributor || current.id().equals(contributor.id()));
		}
	}

	/**
	 * Retorna uma cópia da lista de contribuidores registrados.
	 *
	 * @return lista de contribuidores registrados
	 */
	@Override
	public List<SettingsContributor> getContributors() {
		return new ArrayList<>(contributors);
	}
}
