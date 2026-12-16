package com.dsg.nexusmod.test.fixture;

import org.pf4j.Extension;

import com.dsg.nexusmod.controller.Controller;
import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.ui.ControllerPlugin;

@Extension
public class FixtureControllerExtension implements ControllerPlugin {

	@Override
	public Controller newController(ControllerRoot controllerRoot, Plugin plugin) {
		return null;
	}
}
