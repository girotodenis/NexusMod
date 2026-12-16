package com.dsg.nexusmod.ui;

import org.pf4j.ExtensionPoint;

import com.dsg.nexusmod.controller.Controller;
import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.controller.MenuHost;
import com.dsg.nexusmod.osgi.Plugin;

public interface ControllerPlugin extends ExtensionPoint {

	/**
	 * @deprecated sobrescreva {@link #newController(MenuHost, Plugin)}.
	 */
	@Deprecated
	default Controller newController(ControllerRoot controllerRoot, Plugin plugin) {
		return null;
	}

	default Controller newController(MenuHost controllerRoot, Plugin plugin) {
		if (controllerRoot instanceof ControllerRoot legacy) {
			return newController(legacy, plugin);
		}
		return null;
	}
}
