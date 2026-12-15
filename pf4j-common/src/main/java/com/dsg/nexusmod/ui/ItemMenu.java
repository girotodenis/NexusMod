package com.dsg.nexusmod.ui;

import org.pf4j.ExtensionPoint;

import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.osgi.Plugin;


public interface ItemMenu extends ExtensionPoint{
	
	/**
	 * Adiciona itens de menu lateral. O {@code plugin} identifica o dono dos
	 * itens, permitindo que a base remova os menus automaticamente quando o
	 * plugin for desativado ou removido.
	 */
	void addItemMenu(ControllerRoot controllerRoot, Plugin plugin);

}
