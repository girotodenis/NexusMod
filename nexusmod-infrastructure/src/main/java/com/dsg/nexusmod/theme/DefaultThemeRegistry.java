package com.dsg.nexusmod.theme;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.dsg.nexusmod.ui.ThemeContributor;
import com.dsg.nexusmod.ui.ThemeRegistry;

/**
 * Implementação padrão e thread-safe de {@link ThemeRegistry}.
 * <p>
 * Mantém em memória a lista de {@link ThemeContributor} contribuídos pelos
 * plugins, sem persistência. O registro e a remoção comparam contribuintes por
 * identidade ou pelo identificador retornado por
 * {@link ThemeContributor#id()}, de modo que um plugin possa remover sua
 * contribuição mesmo sem reter a mesma instância.
 * <p>
 * Concorrência: a lista interna usa {@link CopyOnWriteArrayList}, permitindo
 * registro/remoção concorrentes com iteração segura; {@link #getContributors()}
 * devolve uma cópia defensiva.
 *
 * @see ThemeRegistry
 * @see ThemeContributor
 */
public class DefaultThemeRegistry implements ThemeRegistry {

	/** Contribuintes de tema registrados, em lista segura para cópia na escrita. */
	private final List<ThemeContributor> contributors = new CopyOnWriteArrayList<>();

	/**
	 * Registra um contribuinte de tema; valores {@code null} são ignorados.
	 *
	 * @param contributor contribuinte a adicionar
	 */
	@Override
	public void register(ThemeContributor contributor) {
		if (contributor != null) {
			contributors.add(contributor);
		}
	}

	/**
	 * Remove um contribuinte de tema, comparando por identidade ou por
	 * identificador; valores {@code null} são ignorados.
	 *
	 * @param contributor contribuinte a remover
	 */
	@Override
	public void unregister(ThemeContributor contributor) {
		if (contributor != null) {
			contributors.removeIf(current -> current == contributor || current.id().equals(contributor.id()));
		}
	}

	/**
	 * Retorna uma cópia da lista de contribuintes registrados, permitindo
	 * iteração segura pelo chamador.
	 *
	 * @return nova lista com os contribuintes ativos
	 */
	@Override
	public List<ThemeContributor> getContributors() {
		return new ArrayList<>(contributors);
	}
}
