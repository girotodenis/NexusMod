package com.dsg.nexusmod.osgi.pf4j;

import org.pf4j.Extension;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.events.CarteiraAlteradaEvent;
import com.dsg.nexusmod.events.Observer;
import com.dsg.nexusmod.events.ObserverExtension;
import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

@Extension
public class LifecycleProbeExtension implements ObserverExtension {

	@Inject
	private PluginServices services;

	@OnInit
	void onInit() {
		PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, "init");
		if (services != null) {
			PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, "services");
		}
	}

	@OnDispose
	void onDispose() {
		PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, PluginLifecycleProbe.DISPOSE);
	}

	@Observer
	public void onSettings(OpenSettingsRequested event) {
		PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, "observer.settings");
	}

	@Observer
	public void onCarteira(CarteiraAlteradaEvent event) {
		PluginLifecycleProbe.record(LifecycleFixturePlugin.PLUGIN_ID, "observer.carteira");
	}
}
