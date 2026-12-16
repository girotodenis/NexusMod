package com.dsg.nexusmod.test.fixture;

import org.pf4j.Extension;

import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.ui.ItemMenu;

@Extension
public class FixtureMenuExtension implements ItemMenu {

	@Override
	public void addItemMenu(ControllerRoot controllerRoot, Plugin plugin) {
		// O putter de teste registra a contribuição do plugin.
	}
}
