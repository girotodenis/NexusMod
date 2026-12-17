package com.dsg.nexusmod.ui;

import java.util.List;
import java.util.Map;

/**
 * Serviço central de configurações globais. Permite que plugins persistam
 * valores simples (chave/valor) de forma isolada por plugin e registrem
 * seções de configuração na tela de configurações globais.
 *
 * <p>É exposto aos plugins via
 * {@link com.dsg.nexusmod.osgi.PluginServices#settings()} e também pela
 * apresentação. A implementação persiste os valores (normalmente por trás de
 * {@link com.dsg.nexusmod.osgi.PluginSettingsRepository}) e mantém a lista de
 * {@link SettingsContributor} exibida na tela de configurações.</p>
 *
 * <p>Os métodos de registro devem ser chamados na thread de interface quando
 * houver atualização visual; a remoção deve ocorrer no unload do plugin. A
 * implementação deve ser segura para uso concorrente em leituras/gravações de
 * chaves.</p>
 *
 * @see SettingsContributor
 * @see SettingsField
 * @see com.dsg.nexusmod.osgi.PluginSettingsRepository
 */
public interface SettingsService {

	/**
	 * Lê um valor de configuração do plugin.
	 *
	 * @param pluginId     identificador do plugin (namespace)
	 * @param key          chave da configuração
	 * @param defaultValue valor devolvido quando a chave não existe
	 * @return valor persistido ou {@code defaultValue}
	 */
	String get(String pluginId, String key, String defaultValue);

	/**
	 * Grava um valor de configuração do plugin.
	 *
	 * @param pluginId identificador do plugin (namespace)
	 * @param key      chave da configuração
	 * @param value    valor a persistir
	 */
	void set(String pluginId, String key, String value);

	/**
	 * Lista todas as configurações persistidas de um plugin.
	 *
	 * @param pluginId identificador do plugin (namespace)
	 * @return mapa com os pares chave/valor do plugin; vazio se não houver
	 */
	Map<String, String> getAll(String pluginId);

	/**
	 * Registra uma seção de configurações contribuída por um plugin.
	 *
	 * @param contributor contribuidor que descreve a seção e seus campos
	 */
	void register(SettingsContributor contributor);

	/**
	 * Remove uma seção de configurações contribuída por um plugin.
	 *
	 * <p>A implementação padrão não faz nada; implementações reais removem o
	 * contribuidor da lista exibida na tela de configurações.</p>
	 *
	 * @param contributor contribuidor a remover
	 */
	default void unregister(SettingsContributor contributor) {
	}

	/**
	 * Retorna as seções de configurações registradas.
	 *
	 * @return lista de contribuidores ativos; vazia se nenhum
	 */
	List<SettingsContributor> getContributors();

	/**
	 * Registra um listener notificado quando contribuidores de seções de
	 * configuração são adicionados ou removidos.
	 *
	 * <p>A implementação padrão não faz nada, preservando compatibilidade com
	 * implementações que não suportam atualização dinâmica da tela.</p>
	 *
	 * @param listener callback executado após alterações na lista de
	 *                 contribuidores
	 */
	default void addContributorsListener(Runnable listener) {
	}

	/**
	 * Remove um listener previamente registrado por
	 * {@link #addContributorsListener(Runnable)}.
	 *
	 * <p>A implementação padrão não faz nada.</p>
	 *
	 * @param listener callback a remover
	 */
	default void removeContributorsListener(Runnable listener) {
	}
}
