package com.dsg.nexusmod.osgi.pf4j;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.ScreenDefinition;
import com.dsg.nexusmod.ui.ScreenProvider;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

@Extension
public class LegacyOsgiPluginFixture implements ScreenProvider {

	@Inject
	private PluginServices services;

	@OnInit
	void onInit() {
		System.setProperty("nexusmod.annotated.init", "true");
		if (services != null && services.events() != null) {
			System.setProperty("nexusmod.annotated.events", "true");
		}
	}

	@OnDispose
	void onDispose() {
		increment("nexusmod.annotated.dispose");
	}

	@Override
	public List<ScreenDefinition> screens() {
		return List.of();
	}

	private static void increment(String key) {
		int current = Integer.getInteger(key, 0);
		System.setProperty(key, String.valueOf(current + 1));
	}
}
