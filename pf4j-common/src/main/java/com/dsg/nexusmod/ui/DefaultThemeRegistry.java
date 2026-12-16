package com.dsg.nexusmod.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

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
	public boolean unregister(ThemeContributor contributor) {
		return contributor != null && contributors.remove(contributor);
	}

	@Override
	public List<ThemeContributor> getContributors() {
		return new ArrayList<>(contributors);
	}
}
