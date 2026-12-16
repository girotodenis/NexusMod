package com.dsg.nexusmod.controller;

import com.dsg.nexusmod.ui.ScreenDefinition;

/**
 * Operações de menu/navegação expostas aos plugins, sem dependência de toolkit.
 */
public interface MenuHost {

	default void addMenuItem(ScreenDefinition screen) {
	}

	default void showContent(Object screen) {
	}

	default void openScreen(ScreenDefinition screen) {
		showContent(screen);
	}

	default void removeMenu(String id) {
	}

	default void removeMenuByPlugin(String pluginId) {
	}
}
