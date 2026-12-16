package com.dsg.nexusmod.controller;

import javax.swing.JPanel;

/**
 * Segregação das operações de menu/conteúdo expostas aos plugins.
 */
public interface MenuHost {

	void addMenuItem(MenuItem menuItem);

	void removeMenu(String id);

	void removeMenuByPlugin(String pluginId);

	default void showContent(ControllerContent<? extends JPanel> controller) {
	}
}
