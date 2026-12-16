package com.dsg.nexusmod.updates;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * Implementação em memória de {@link SettingsService} usada exclusivamente nos
 * testes de atualização de plugins.
 *
 * Armazena valores por plugin em um mapa encadeado, permitindo verificar a
 * persistência de configurações sem tocar no armazenamento real do aplicativo.
 * Registros de contribuidores não são suportados e são ignorados.
 */
final class InMemorySettingsService implements SettingsService {

    private final Map<String, Map<String, String>> values = new LinkedHashMap<>();

    /**
     * Lê um valor previamente armazenado para o plugin e chave informados.
     *
     * @param pluginId identificador do plugin
     * @param key chave da configuração
     * @param defaultValue valor retornado quando o plugin ou a chave não existem
     * @return valor armazenado ou {@code defaultValue}
     */
    @Override
    public String get(String pluginId, String key, String defaultValue) {
        Map<String, String> map = values.get(pluginId);
        if (map == null) {
            return defaultValue;
        }
        return map.getOrDefault(key, defaultValue);
    }

    /**
     * Armazena um valor de configuração para o plugin informado, criando o mapa do
     * plugin quando necessário.
     *
     * @param pluginId identificador do plugin
     * @param key chave da configuração
     * @param value valor a ser persistido
     */
    @Override
    public void set(String pluginId, String key, String value) {
        values.computeIfAbsent(pluginId, k -> new LinkedHashMap<>()).put(key, value);
    }

    /**
     * Retorna uma cópia das configurações do plugin.
     *
     * @param pluginId identificador do plugin
     * @return novo mapa com todas as chaves e valores do plugin, vazio se não houver
     * registros
     */
    @Override
    public Map<String, String> getAll(String pluginId) {
        Map<String, String> map = values.get(pluginId);
        return map == null ? new LinkedHashMap<>() : new LinkedHashMap<>(map);
    }

    /**
     * Ignora o registro de contribuidores de configuração, pois esse recurso não é
     * utilizado pelos testes.
     *
     * @param contributor contribuidor a ser registrado (ignorado)
     */
    @Override
    public void register(SettingsContributor contributor) {
        // não utilizado nos testes
    }

    /**
     * Retorna sempre uma lista vazia de contribuidores de configuração.
     *
     * @return lista vazia mutável
     */
    @Override
    public List<SettingsContributor> getContributors() {
        return new ArrayList<>();
    }
}
