package com.dsg.nexusmod.ui;

import java.util.List;

/**
 * Catálogo de temas contribuídos por plugins.
 */
public interface ThemeRegistry {

	void register(ThemeContributor contributor);

	/**
	 * Remove um tema previamente registrado (usado ao remover/restaurar
	 * plugins).
	 */
	default boolean unregister(ThemeContributor contributor) {
		return false;
	}

	List<ThemeContributor> getContributors();
}
