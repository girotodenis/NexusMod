package com.dsg.nexusmod.controller;

import com.dsg.nexusmod.ui.SidePanelContributor;

/**
 * Segregação das operações de painéis laterais expostas aos plugins.
 */
public interface SidePanelHost {

	default void openSidePanel(String id) {
	}

	default void closeSidePanel() {
	}

	default void toggleSidePanel(String id) {
	}

	default void collapseSidePanel() {
	}

	default void expandSidePanel() {
	}

	default boolean isSidePanelOpen() {
		return false;
	}

	default boolean isSidePanelCollapsed() {
		return false;
	}

	default void refreshFooterActions() {
	}

	default void addSidePanel(SidePanelContributor contributor, String pluginId) {
	}

	default void removeSidePanel(String id) {
	}
}
