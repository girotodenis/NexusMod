package com.dsg.nexusmod.theme;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.dsg.nexusmod.ui.ThemeContributor;
import com.dsg.nexusmod.ui.ThemeRegistry;

/**
 * Implementação padrão e thread-safe de {@link ThemeRegistry}.
 */
public class DefaultThemeRegistry implements ThemeRegistry {

	private final List<ThemeContributor> contributors = new CopyOnWriteArrayList<>();

	@Override
	public void register(ThemeContributor contributor) {
		if (contributor != null) {
			contributors.add(contributor);
		}
	}

	@Override
	public List<ThemeContributor> getContributors() {
		return new ArrayList<>(contributors);
	}
}
