package com.dsg.nexusmod.osgi.pf4j;

import org.pf4j.Extension;

import com.dsg.nexusmod.events.Observer;
import com.dsg.nexusmod.events.ObserverExtension;
import com.dsg.nexusmod.events.OpenSettingsRequested;

@Extension
public class FixtureObserverExtension implements ObserverExtension {

	@Observer
	public void aoAbrirConfiguracoes(OpenSettingsRequested event) {
		System.setProperty("nexusmod.observer.received", event.getClass().getSimpleName());
	}
}
