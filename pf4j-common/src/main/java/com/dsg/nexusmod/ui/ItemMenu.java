package com.dsg.nexusmod.ui;

import org.pf4j.ExtensionPoint;

import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.controller.MenuHost;
import com.dsg.nexusmod.osgi.Plugin;

public interface ItemMenu extends ExtensionPoint {

	/**
	 * @deprecated sobrescreva {@link #addItemMenu(MenuHost, Plugin)}.
	 */
	@Deprecated
	default void addItemMenu(ControllerRoot controllerRoot, Plugin plugin) {
	}

	/**
	 * Adiciona itens de menu lateral usando o contrato segregado {@link MenuHost}.
	 * Plugins antigos que sobrescrevem a sobrecarga legada continuam funcionando.
	 */
	default void addItemMenu(MenuHost controllerRoot, Plugin plugin) {
		if (controllerRoot instanceof ControllerRoot legacy) {
			addItemMenu(legacy, plugin);
		}
	}
}
