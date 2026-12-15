package com.dsg.nexusmod.ui;

import java.util.List;

/**
 * Catálogo de temas contribuídos por plugins.
 */
public interface ThemeRegistry {

	void register(ThemeContributor contributor);

	List<ThemeContributor> getContributors();
}
