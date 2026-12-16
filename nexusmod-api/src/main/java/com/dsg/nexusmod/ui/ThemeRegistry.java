package com.dsg.nexusmod.ui;

import java.util.List;

/**
 * Catálogo de temas contribuídos por plugins.
 *
 * <p>Mantém os {@link ThemeContributor} disponíveis para a tela de
 * configurações e para aplicação do tema. O host registra contribuições ao
 * carregar extensões e as remove no unload do plugin.</p>
 *
 * @see ThemeContributor
 * @see com.dsg.nexusmod.controller.ThemeService
 */
public interface ThemeRegistry {

	/**
	 * Registra um tema contribuído por um plugin.
	 *
	 * @param contributor contribuição de tema
	 */
	void register(ThemeContributor contributor);

	/**
	 * Remove um tema contribuído por um plugin.
	 *
	 * <p>A implementação padrão não faz nada; implementações reais removem o
	 * contribuidor do catálogo.</p>
	 *
	 * @param contributor contribuição de tema a remover
	 */
	default void unregister(ThemeContributor contributor) {
	}

	/**
	 * Retorna os temas registrados.
	 *
	 * @return lista de contribuições de tema ativas; vazia se nenhuma
	 */
	List<ThemeContributor> getContributors();
}
